package com.myuiu.data.elms

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess

/** A Google Drive / Docs item referenced from ELMS. */
data class DriveRef(val id: String, val type: Type) {
    enum class Type { FILE, FOLDER, DOCUMENT, PRESENTATION, SPREADSHEET }

    val isFolder: Boolean get() = type == Type.FOLDER

    val viewUrl: String
        get() = when (type) {
            Type.FILE -> "https://drive.google.com/file/d/$id/view"
            Type.FOLDER -> "https://drive.google.com/drive/folders/$id"
            Type.DOCUMENT -> "https://docs.google.com/document/d/$id/edit"
            Type.PRESENTATION -> "https://docs.google.com/presentation/d/$id/edit"
            Type.SPREADSHEET -> "https://docs.google.com/spreadsheets/d/$id/edit"
        }

    /** Direct download (files) or export (Google Docs/Slides/Sheets). Null for folders. */
    val downloadUrl: String?
        get() = when (type) {
            Type.FILE -> "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t"
            Type.DOCUMENT -> "https://docs.google.com/document/d/$id/export?format=pdf"
            Type.PRESENTATION -> "https://docs.google.com/presentation/d/$id/export/pdf"
            Type.SPREADSHEET -> "https://docs.google.com/spreadsheets/d/$id/export?format=xlsx"
            Type.FOLDER -> null
        }

    /** Extension for exported Google files, which have no file name of their own. */
    val exportExtension: String?
        get() = when (type) {
            Type.DOCUMENT, Type.PRESENTATION -> "pdf"
            Type.SPREADSHEET -> "xlsx"
            else -> null
        }
}

/** A link found in ELMS text, with the text the teacher gave it. */
data class FoundLink(val url: String, val label: String?)

object DriveLinks {
    private const val ID = "([A-Za-z0-9_-]{10,})"
    private val patterns: List<Pair<Regex, DriveRef.Type>> = listOf(
        Regex("drive\\.google\\.com/(?:[^\\s\"'<>]*?/)?folders/$ID") to DriveRef.Type.FOLDER,
        Regex("drive\\.google\\.com/file/(?:u/\\d+/)?d/$ID") to DriveRef.Type.FILE,
        Regex("docs\\.google\\.com/document/(?:u/\\d+/)?d/$ID") to DriveRef.Type.DOCUMENT,
        Regex("docs\\.google\\.com/presentation/(?:u/\\d+/)?d/$ID") to DriveRef.Type.PRESENTATION,
        Regex("docs\\.google\\.com/spreadsheets/(?:u/\\d+/)?d/$ID") to DriveRef.Type.SPREADSHEET,
        Regex("drive\\.google\\.com/(?:open|uc)\\?(?:[^\\s\"'<>]*&(?:amp;)?)?id=$ID") to DriveRef.Type.FILE,
    )

    fun parse(url: String): DriveRef? {
        for ((regex, type) in patterns) {
            val m = regex.find(url) ?: continue
            return DriveRef(m.groupValues[1], type)
        }
        return null
    }

    private val anchor = Regex("<a\\s[^>]*href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val bareUrl = Regex("https?://[^\\s\"'<>]+")

    /** All links in a piece of ELMS HTML (anchors first, then bare URLs in the text). */
    fun findLinks(html: String?): List<FoundLink> {
        if (html.isNullOrBlank()) return emptyList()
        val out = LinkedHashMap<String, FoundLink>()
        for (m in anchor.findAll(html)) {
            val url = Html.decode(m.groupValues[1]).trim()
            val label = Html.text(m.groupValues[2]).takeIf { it.isNotBlank() && !it.startsWith("http") }
            out.getOrPut(url) { FoundLink(url, label) }
        }
        val withoutAnchors = anchor.replace(html, " ")
        for (m in bareUrl.findAll(withoutAnchors)) {
            val url = Html.decode(m.value).trimEnd('.', ',', ')', ';')
            out.getOrPut(url) { FoundLink(url, null) }
        }
        return out.values.toList()
    }

    fun findDriveRefs(html: String?): List<Pair<DriveRef, String?>> =
        findLinks(html).mapNotNull { link -> parse(link.url)?.let { it to link.label } }
            .distinctBy { it.first.id }
}

/** Reads public Google Drive folders (the "anyone with the link" kind). */
class DriveClient(private val http: HttpClient) {

    data class Entry(val ref: DriveRef, val name: String)

    /** Lists a public folder, or returns null if it's private or unavailable. */
    suspend fun listFolder(folderId: String): List<Entry>? {
        val response = runCatching {
            http.get("https://drive.google.com/embeddedfolderview?id=$folderId") {
                header("Accept-Language", "en")
            }
        }.getOrNull() ?: return null
        if (!response.status.isSuccess()) return null
        return parseFolderView(response.bodyAsText())
    }

    companion object {
        private val entryStart = Regex("class=\"flip-entry\"")
        private val entryId = Regex("id=\"entry-([A-Za-z0-9_-]+)\"")
        private val entryHref = Regex("href=\"([^\"]+)\"")
        private val entryTitle = Regex("class=\"flip-entry-title\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)

        /** Parses Drive's embedded folder view. Null means "not a readable folder". */
        fun parseFolderView(html: String): List<Entry>? {
            if (!html.contains("flip-entries") && !html.contains("flip-entry")) {
                return null // sign-in page or error: private folder
            }
            val chunks = html.split(entryStart).drop(1)
            return chunks.mapNotNull { chunk ->
                val id = entryId.find(chunk)?.groupValues?.get(1)
                val href = entryHref.find(chunk)?.groupValues?.get(1)?.let(Html::decode)
                val name = entryTitle.find(chunk)?.groupValues?.get(1)?.let(Html::text)?.trim()
                val ref = href?.let(DriveLinks::parse) ?: id?.let { DriveRef(it, DriveRef.Type.FILE) }
                if (ref == null || name.isNullOrEmpty()) null else Entry(ref, name)
            }
        }
    }
}

/** Minimal HTML helpers (no dependency on an HTML parser). */
object Html {
    private val tags = Regex("<[^>]+>")
    private val spaces = Regex("\\s+")
    private val numeric = Regex("&#(x?)([0-9a-fA-F]+);")

    fun text(html: String): String = decode(tags.replace(html, " ")).replace(spaces, " ").trim()

    fun decode(s: String): String {
        var out = s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&apos;", "'").replace("&nbsp;", " ")
        out = numeric.replace(out) { m ->
            val code = if (m.groupValues[1].isNotEmpty()) m.groupValues[2].toIntOrNull(16) else m.groupValues[2].toIntOrNull()
            code?.let { c -> if (c in 0..0xFFFF) c.toChar().toString() else m.value } ?: m.value
        }
        return out
    }
}
