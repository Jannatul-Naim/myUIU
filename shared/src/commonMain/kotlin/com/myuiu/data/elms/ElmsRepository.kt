package com.myuiu.data.elms

import io.ktor.http.decodeURLPart
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.myuiu.data.AppSettings
import com.myuiu.data.CredentialStore
import com.myuiu.domain.elms.DownloadState
import com.myuiu.domain.elms.ElmsCourse
import com.myuiu.domain.elms.ElmsItem
import com.myuiu.domain.elms.ElmsLibrary
import com.myuiu.domain.elms.ItemKind
import com.myuiu.domain.elms.ScanSummary
import com.myuiu.domain.portal.Portal
import com.myuiu.platform.Platform
import com.myuiu.platform.SaveRequest
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/** Why a scan or download couldn't run. */
class ElmsException(message: String, val needsLogin: Boolean = false) : Exception(message)

/** Merges a fresh scan into the saved library: marks new/updated items, keeps local state. */
object LibraryMerger {
    fun merge(old: ElmsLibrary, scan: ScanResult, nowMillis: Long): Pair<ElmsLibrary, ScanSummary> {
        val firstScan = old.lastScan == 0L
        val oldByKey = old.items.associateBy { it.key }
        var newCount = 0
        var updatedCount = 0
        val merged = scan.items.map { fresh ->
            val prev = oldByKey[fresh.key]
            when {
                prev == null -> {
                    if (!firstScan) newCount++
                    fresh.copy(firstSeen = nowMillis, isNew = !firstScan)
                }
                fresh.modified > 0 && prev.modified > 0 && fresh.modified != prev.modified -> {
                    updatedCount++
                    fresh.copy(
                        firstSeen = prev.firstSeen,
                        isNew = true,
                        updated = true,
                        // Keep the old copy until the new one is downloaded over it.
                        download = DownloadState.NONE,
                        saved = prev.saved,
                    )
                }
                else -> fresh.copy(
                    firstSeen = prev.firstSeen,
                    isNew = prev.isNew,
                    updated = prev.updated,
                    download = prev.download,
                    saved = prev.saved,
                )
            }
        }
        val library = ElmsLibrary(
            lastScan = nowMillis,
            userName = scan.userName,
            courses = scan.courses,
            items = merged,
        )
        return library to ScanSummary(scan.courses.size, merged.size, newCount, updatedCount)
    }
}

/**
 * The ELMS file manager: scanning, the saved library, downloads.
 * All state is observable Compose state, so screens update automatically.
 */
class ElmsRepository(
    private val platform: Platform,
    private val credentials: CredentialStore,
    private val settings: AppSettings,
    private val scope: CoroutineScope,
    private val now: () -> Long,
) {
    private val moodle = MoodleClient(platform.http)
    private val scanner = ElmsScanner(moodle, DriveClient(platform.http))
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val mutex = Mutex()

    var library by mutableStateOf(load())
        private set

    data class ScanProgress(val message: String, val fraction: Float)

    var scanProgress by mutableStateOf<ScanProgress?>(null)
        private set
    var lastError by mutableStateOf<ElmsException?>(null)
    var lastSummary by mutableStateOf<ScanSummary?>(null)
        private set
    var warnings by mutableStateOf<List<String>>(emptyList())
        private set

    /** Keys of items currently downloading. */
    var downloading by mutableStateOf<Set<String>>(emptySet())
        private set

    val isScanning: Boolean get() = scanProgress != null
    val hasLogin: Boolean get() = credentials.load(Portal.ELMS) != null

    private var scanJob: Job? = null

    fun startScan() {
        if (scanJob?.isActive == true) return
        lastError = null
        scanJob = scope.launch {
            try {
                scanProgress = ScanProgress("Signing in to ELMS…", 0f)
                val result = withToken { token ->
                    scanner.scan(token, now() / 1000) { msg, f -> scanProgress = ScanProgress(msg, f) }
                }
                val (merged, summary) = mutex.withLock {
                    LibraryMerger.merge(library, result, now()).also { (lib, _) -> update(lib) }
                }
                lastSummary = summary
                warnings = result.warnings
                if (settings.elmsAutoDownload && (!settings.elmsWifiOnly || platform.isUnmeteredNetwork())) {
                    merged.items.filter { it.isDownloadable && it.download == DownloadState.NONE }.forEach { download(it) }
                }
            } catch (e: ElmsException) {
                lastError = e
            } catch (e: MoodleException) {
                lastError = ElmsException("ELMS: ${e.message}")
            } catch (e: Exception) {
                lastError = ElmsException("Scan failed: ${e.message ?: e::class.simpleName}. Check your internet connection.")
            } finally {
                scanProgress = null
            }
        }
    }

    /** Runs [block] with a valid token, signing in again once if the old token expired. */
    private suspend fun <T> withToken(block: suspend (String) -> T): T {
        val token = credentials.elmsToken ?: signIn()
        return try {
            block(token)
        } catch (e: MoodleException) {
            if (e.errorCode != "invalidtoken" && e.errorCode != "accessexception") throw e
            credentials.elmsToken = null
            block(signIn())
        }
    }

    private suspend fun signIn(): String {
        val login = credentials.load(Portal.ELMS)
            ?: throw ElmsException("Add your ELMS login first, so the app can read your courses.", needsLogin = true)
        return try {
            moodle.login(login.username, login.password).also { credentials.elmsToken = it }
        } catch (e: MoodleException) {
            if (e.errorCode == "invalidlogin") {
                throw ElmsException("ELMS rejected the saved username or password. Update it in Settings.", needsLogin = true)
            }
            throw ElmsException("Couldn't sign in to ELMS: ${e.message}")
        }
    }

    fun download(item: ElmsItem) {
        if (item.key in downloading) return
        if (item.kind == ItemKind.DRIVE_FOLDER) {
            library.items.filter { it.parentKey == item.key && it.download != DownloadState.DOWNLOADED }.forEach(::download)
            return
        }
        if (!item.isDownloadable) return
        downloading = downloading + item.key
        scope.launch {
            try {
                val result = when (item.kind) {
                    ItemKind.FILE -> withToken { token -> fetch(item, moodle.authorizedFileUrl(item.downloadUrl!!, token)) }
                    else -> fetch(item, item.downloadUrl!!)
                }
                updateItem(item.key) { it.copy(download = result.first, saved = result.second ?: it.saved, isNew = false, updated = false) }
            } catch (e: Exception) {
                updateItem(item.key) { it.copy(download = DownloadState.FAILED) }
            } finally {
                downloading = downloading - item.key
            }
        }
    }

    fun downloadAll(courseId: Long) {
        library.itemsFor(courseId).filter { it.isDownloadable && it.download != DownloadState.DOWNLOADED }.forEach(::download)
    }

    private suspend fun fetch(item: ElmsItem, url: String): Pair<DownloadState, com.myuiu.platform.SavedFile?> {
        val course = library.courses.firstOrNull { it.id == item.courseId }
        return platform.http.prepareGet(url).execute { response ->
            val type = response.contentType()
            val isHtml = type?.contentSubtype == "html"
            val expectsHtml = item.fileName?.endsWith(".html", true) == true || item.fileName?.endsWith(".htm", true) == true
            when {
                // Google sends a sign-in page instead of the file for private links.
                item.kind == ItemKind.DRIVE_FILE && (isHtml || response.status.value in listOf(401, 403)) ->
                    DownloadState.PRIVATE to null
                !response.status.isSuccess() || (isHtml && !expectsHtml) -> DownloadState.FAILED to null
                else -> {
                    val name = fileNameFor(item, response.headers[HttpHeaders.ContentDisposition])
                    item.saved?.let { old -> runCatching { platform.files.delete(old) } }
                    val saved = platform.files.save(
                        SaveRequest(
                            folders = listOf(ROOT_FOLDER, folderName(course, item.courseId)) + item.folderPath.map(::safeName),
                            fileName = safeName(name),
                            mimeType = type?.let { "${it.contentType}/${it.contentSubtype}" } ?: item.mimeType,
                        ),
                        response.bodyAsChannel(),
                    )
                    DownloadState.DOWNLOADED to saved
                }
            }
        }
    }

    fun open(item: ElmsItem) {
        markSeen(item)
        val saved = item.saved
        if (saved != null && item.download == DownloadState.DOWNLOADED && platform.files.exists(saved)) {
            if (platform.files.open(saved, item.mimeType)) return
        }
        platform.openInBrowser(item.url)
    }

    /** Tap on an item: open it if saved, download it if not, open links in the browser. */
    fun onItemClick(item: ElmsItem) {
        when {
            item.download == DownloadState.DOWNLOADED -> open(item)
            item.isDownloadable && item.download != DownloadState.PRIVATE -> {
                markSeen(item)
                download(item)
            }
            item.kind == ItemKind.DRIVE_FOLDER -> {
                markSeen(item)
                if (library.items.any { it.parentKey == item.key }) download(item) else openInBrowser(item)
            }
            else -> openInBrowser(item)
        }
    }

    fun openInBrowser(item: ElmsItem) {
        markSeen(item)
        platform.openInBrowser(item.url)
    }

    fun markSeen(item: ElmsItem) {
        if (item.isNew) updateItem(item.key) { it.copy(isNew = false, updated = false) }
    }

    fun markAllSeen(courseId: Long? = null) {
        update(library.copy(items = library.items.map {
            if (courseId == null || it.courseId == courseId) it.copy(isNew = false, updated = false) else it
        }))
    }

    private fun updateItem(key: String, change: (ElmsItem) -> ElmsItem) {
        update(library.copy(items = library.items.map { if (it.key == key) change(it) else it }))
    }

    private fun update(newLibrary: ElmsLibrary) {
        library = newLibrary
        platform.appData.writeText(FILE, json.encodeToString(ElmsLibrary.serializer(), newLibrary))
    }

    private fun load(): ElmsLibrary =
        platform.appData.readText(FILE)?.let { runCatching { json.decodeFromString(ElmsLibrary.serializer(), it) }.getOrNull() }
            ?: ElmsLibrary()

    companion object {
        private const val FILE = "elms_library.json"
        const val ROOT_FOLDER = "myUIU"

        fun folderName(course: ElmsCourse?, courseId: Long): String =
            safeName(course?.name?.takeIf { it.isNotBlank() } ?: course?.shortName ?: "Course $courseId")

        private val unsafe = Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]")
        private val reserved = Regex("^(CON|PRN|AUX|NUL|COM\\d|LPT\\d)(\\..*)?$", RegexOption.IGNORE_CASE)

        /** A file or folder name that is valid on Android and Windows. */
        fun safeName(name: String): String {
            var s = unsafe.replace(name, "_").trim().trimEnd('.', ' ')
            if (s.isEmpty()) s = "file"
            if (reserved.matches(s)) s = "_$s"
            if (s.length > 120) {
                val ext = s.substringAfterLast('.', "").take(10)
                s = s.take(110).trimEnd() + if (ext.isNotEmpty()) ".$ext" else ""
            }
            return s
        }

        private val cdStar = Regex("filename\\*\\s*=\\s*(?:UTF-8|utf-8)''([^;]+)")
        private val cdPlain = Regex("filename\\s*=\\s*\"?([^\";]+)\"?")

        fun fileNameFor(item: ElmsItem, contentDisposition: String?): String {
            val fromHeader = contentDisposition?.let { cd ->
                cdStar.find(cd)?.groupValues?.get(1)?.let { runCatching { it.decodeURLPart() }.getOrNull() }
                    ?: cdPlain.find(cd)?.groupValues?.get(1)
            }?.trim()?.takeIf { it.isNotEmpty() }
            val base = fromHeader ?: item.fileName ?: item.title
            val ext = item.exportExtension
            return if (ext != null && !base.endsWith(".$ext", ignoreCase = true)) "$base.$ext" else base
        }
    }
}
