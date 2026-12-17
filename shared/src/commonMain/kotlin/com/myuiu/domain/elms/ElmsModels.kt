package com.myuiu.domain.elms

import com.myuiu.platform.SavedFile
import kotlinx.serialization.Serializable

@Serializable
data class ElmsCourse(
    val id: Long,
    val name: String,
    val shortName: String = "",
)

@Serializable
enum class ItemKind {
    /** A file uploaded to ELMS (slides, PDFs, documents). */
    FILE,

    /** A Google Drive file or a Google Docs/Slides/Sheets document. */
    DRIVE_FILE,

    /** A Google Drive folder; its public files are listed as children. */
    DRIVE_FOLDER,

    /** Any other link (videos, websites). Opened in the browser, not downloaded. */
    LINK,
}

@Serializable
enum class DownloadState { NONE, DOWNLOADED, FAILED, PRIVATE }

/** One thing found by an ELMS scan, plus what the app knows about it locally. */
@Serializable
data class ElmsItem(
    /** Stable id, unique within the library. */
    val key: String,
    val courseId: Long,
    /** Where it appeared: an ELMS topic name, "Announcements", "Assignments" or a Drive folder. */
    val section: String,
    val title: String,
    val kind: ItemKind,
    /** Page to open in a browser. */
    val url: String,
    /** Moodle file URL (FILE) or Drive download/export URL (DRIVE_FILE). */
    val downloadUrl: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val size: Long = 0,
    /** Last change on the server, epoch seconds (0 = unknown). */
    val modified: Long = 0,
    /** Extension for exported Google files ("pdf", "xlsx"). */
    val exportExtension: String? = null,
    /** Drive folder item this file was found in. */
    val parentKey: String? = null,
    /** Sub-folders under the course folder where the file is saved. */
    val folderPath: List<String> = emptyList(),

    // Local tracking, carried over between scans.
    val firstSeen: Long = 0,
    val isNew: Boolean = false,
    val updated: Boolean = false,
    val download: DownloadState = DownloadState.NONE,
    val saved: SavedFile? = null,
) {
    val isDownloadable: Boolean get() = kind == ItemKind.FILE || kind == ItemKind.DRIVE_FILE
}

@Serializable
data class ElmsLibrary(
    val lastScan: Long = 0,
    val userName: String = "",
    val courses: List<ElmsCourse> = emptyList(),
    val items: List<ElmsItem> = emptyList(),
) {
    fun itemsFor(courseId: Long) = items.filter { it.courseId == courseId }
    fun newCount(courseId: Long? = null) = items.count { it.isNew && (courseId == null || it.courseId == courseId) }
}

/** Result of comparing a fresh scan with the saved library. */
data class ScanSummary(val courses: Int, val items: Int, val newItems: Int, val updatedItems: Int)
