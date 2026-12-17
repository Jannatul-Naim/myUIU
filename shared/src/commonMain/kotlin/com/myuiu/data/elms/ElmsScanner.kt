package com.myuiu.data.elms

import com.myuiu.domain.elms.ElmsCourse
import com.myuiu.domain.elms.ElmsItem
import com.myuiu.domain.elms.ItemKind

/** What one scan found on the server (no local tracking yet). */
data class ScanResult(
    val userName: String,
    val courses: List<ElmsCourse>,
    val items: List<ElmsItem>,
    /** Parts of ELMS that couldn't be read (shown as a warning, scan still succeeds). */
    val warnings: List<String>,
)

/**
 * Collects every file, Drive link and other link from the current trimester's courses:
 * course topics (files, folders, links, text), pages, announcements and assignments.
 * Public Drive folders are opened so new files inside them are found too.
 */
class ElmsScanner(
    private val moodle: MoodleClient,
    private val drive: DriveClient,
) {
    suspend fun scan(
        token: String,
        nowSeconds: Long,
        progress: (message: String, fraction: Float) -> Unit,
    ): ScanResult {
        val warnings = mutableListOf<String>()
        progress("Connecting to ELMS…", 0f)
        val site = moodle.siteInfo(token)
        val moodleCourses = moodle.currentCourses(token, site.userid, nowSeconds)
        val courses = moodleCourses.map {
            ElmsCourse(id = it.id, name = Html.text(it.fullname), shortName = Html.text(it.shortname))
        }
        val ids = courses.map { it.id }
        val items = LinkedHashMap<String, ElmsItem>()
        fun add(item: ElmsItem) {
            items.putIfAbsent(item.key, item)
        }

        // Course topics.
        courses.forEachIndexed { index, course ->
            progress("Reading ${course.shortName.ifBlank { course.name }}…", 0.1f + 0.5f * index / courses.size.coerceAtLeast(1))
            val sections = runCatching { moodle.courseContents(token, course.id) }.getOrElse {
                warnings += "Couldn't read ${course.name}: ${it.message}"
                return@forEachIndexed
            }
            for (section in sections) {
                val sectionName = Html.text(section.name).ifBlank { "General" }
                linkItems(course.id, sectionName, section.summary).forEach(::add)
                for (module in section.modules) {
                    if (!module.uservisible) continue
                    moduleItems(course.id, sectionName, module).forEach(::add)
                }
            }
        }

        if (ids.isNotEmpty()) {
            progress("Reading pages and assignments…", 0.62f)
            runCatching { moodle.pages(token, ids) }.onSuccess { pages ->
                for (page in pages) {
                    linkItems(page.course, Html.text(page.name), page.intro + " " + page.content).forEach(::add)
                }
            }.onFailure { warnings += "Pages: ${it.message}" }

            runCatching { moodle.assignments(token, ids) }.onSuccess { assignCourses ->
                for (ac in assignCourses) for (a in ac.assignments) {
                    val section = "Assignments"
                    a.attachments.forEach { add(fileItem(ac.id, section, it, Html.text(a.name))) }
                    linkItems(ac.id, section, a.intro).forEach(::add)
                }
            }.onFailure { warnings += "Assignments: ${it.message}" }

            progress("Reading announcements…", 0.7f)
            runCatching { moodle.forums(token, ids) }.onSuccess { forums ->
                for (forum in forums.filter { it.type == "news" }) {
                    val posts = runCatching { moodle.discussions(token, forum.id) }.getOrElse {
                        warnings += "Announcements: ${it.message}"
                        emptyList()
                    }
                    for (post in posts) {
                        val section = "Announcements"
                        val postTitle = Html.text(post.name.ifBlank { post.subject })
                        post.attachments.forEach { add(fileItem(forum.course, section, it, postTitle)) }
                        linkItems(forum.course, section, post.message).forEach(::add)
                    }
                }
            }.onFailure { warnings += "Announcements: ${it.message}" }
        }

        // Open public Drive folders so new files inside them are noticed.
        val folders = items.values.filter { it.kind == ItemKind.DRIVE_FOLDER }
        folders.forEachIndexed { index, folder ->
            progress("Checking Google Drive folders…", 0.75f + 0.25f * index / folders.size.coerceAtLeast(1))
            driveFolderChildren(folder).forEach(::add)
        }

        progress("Done", 1f)
        return ScanResult(Html.text(site.fullname), courses, items.values.toList(), warnings)
    }

    private fun moduleItems(courseId: Long, section: String, module: CourseModule): List<ElmsItem> {
        val out = mutableListOf<ElmsItem>()
        val title = Html.text(module.name)
        when (module.modname) {
            "resource", "folder" -> module.contents.filter { it.type == "file" && it.fileurl.isNotBlank() }.forEach { c ->
                val subPath = if (module.modname == "folder") {
                    listOf(title) + (c.filepath ?: "/").split('/').filter { it.isNotBlank() }
                } else {
                    emptyList()
                }
                out += fileItem(courseId, section, c, if (module.modname == "resource") title else null)
                    .copy(folderPath = subPath)
            }
            "url" -> {
                val link = module.contents.firstOrNull { it.type == "url" }?.fileurl ?: module.url
                if (!link.isNullOrBlank()) out += linkItem(courseId, section, link, title, module.url)
            }
        }
        out += linkItems(courseId, section, module.description)
        return out
    }

    private fun fileItem(courseId: Long, section: String, c: ModuleContent, label: String?): ElmsItem {
        val name = c.filename.ifBlank { "file" }
        val title = when {
            label.isNullOrBlank() -> name
            label.equals(name.substringBeforeLast('.'), ignoreCase = true) -> name
            else -> "$label ($name)"
        }
        val cleanUrl = c.fileurl.substringBefore("?")
        return ElmsItem(
            key = "c$courseId:file:$cleanUrl",
            courseId = courseId,
            section = section,
            title = title,
            kind = ItemKind.FILE,
            url = c.fileurl.replace("/webservice/pluginfile.php", "/pluginfile.php"),
            downloadUrl = c.fileurl,
            fileName = name,
            mimeType = c.mimetype,
            size = c.filesize,
            modified = c.timemodified,
        )
    }

    private fun linkItem(courseId: Long, section: String, link: String, label: String?, pageUrl: String?): ElmsItem {
        val drive = DriveLinks.parse(link)
        return if (drive != null) driveItem(courseId, section, drive, label) else ElmsItem(
            key = "c$courseId:link:$link",
            courseId = courseId,
            section = section,
            title = label?.takeIf { it.isNotBlank() } ?: link,
            kind = ItemKind.LINK,
            url = link.ifBlank { pageUrl.orEmpty() },
        )
    }

    /** Google Drive links inside ELMS text (other links in text are ignored as noise). */
    private fun linkItems(courseId: Long, section: String, html: String?): List<ElmsItem> =
        DriveLinks.findDriveRefs(html).map { (ref, label) -> driveItem(courseId, section, ref, label) }

    private fun driveItem(courseId: Long, section: String, ref: DriveRef, label: String?): ElmsItem {
        val fallback = when (ref.type) {
            DriveRef.Type.FOLDER -> "Google Drive folder"
            DriveRef.Type.DOCUMENT -> "Google Doc"
            DriveRef.Type.PRESENTATION -> "Google Slides"
            DriveRef.Type.SPREADSHEET -> "Google Sheet"
            DriveRef.Type.FILE -> "Google Drive file"
        }
        return ElmsItem(
            key = "c$courseId:drive:${ref.id}",
            courseId = courseId,
            section = section,
            title = label?.takeIf { it.isNotBlank() } ?: fallback,
            kind = if (ref.isFolder) ItemKind.DRIVE_FOLDER else ItemKind.DRIVE_FILE,
            url = ref.viewUrl,
            downloadUrl = ref.downloadUrl,
            exportExtension = ref.exportExtension,
        )
    }

    private suspend fun driveFolderChildren(folder: ElmsItem, depth: Int = 0, path: List<String> = listOf(folder.title)): List<ElmsItem> {
        val folderId = DriveLinks.parse(folder.url)?.id ?: return emptyList()
        val entries = drive.listFolder(folderId) ?: return emptyList()
        val out = mutableListOf<ElmsItem>()
        for (entry in entries.take(MAX_FOLDER_ENTRIES)) {
            if (entry.ref.isFolder) {
                if (depth < MAX_FOLDER_DEPTH) {
                    val sub = folder.copy(key = "c${folder.courseId}:drive:${entry.ref.id}", url = entry.ref.viewUrl, title = entry.name)
                    out += driveFolderChildren(sub, depth + 1, path + entry.name).map { it.copy(parentKey = folder.parentKey ?: folder.key) }
                }
                continue
            }
            out += ElmsItem(
                key = "c${folder.courseId}:drive:${entry.ref.id}",
                courseId = folder.courseId,
                section = folder.section,
                title = entry.name,
                kind = ItemKind.DRIVE_FILE,
                url = entry.ref.viewUrl,
                downloadUrl = entry.ref.downloadUrl,
                fileName = entry.ref.exportExtension?.let { ext -> "${entry.name}.$ext" } ?: entry.name,
                exportExtension = entry.ref.exportExtension,
                parentKey = folder.parentKey ?: folder.key,
                folderPath = path,
            )
        }
        return out
    }

    private companion object {
        const val MAX_FOLDER_DEPTH = 2
        const val MAX_FOLDER_ENTRIES = 300
    }
}
