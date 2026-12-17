package com.myuiu.ui.elms

import com.myuiu.data.elms.ElmsRepository
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Badge
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.myuiu.AppGraph
import com.myuiu.domain.elms.DownloadState
import com.myuiu.domain.elms.ElmsItem
import com.myuiu.domain.elms.ItemKind
import com.myuiu.ui.BackTopBar
import com.myuiu.ui.formatBytes

@Composable
fun ElmsCourseScreen(graph: AppGraph, courseId: Long, onBack: () -> Unit) {
    val elms = graph.elms
    val course = elms.library.courses.firstOrNull { it.id == courseId }
    val all = elms.library.itemsFor(courseId)
    var onlyNew by remember { mutableStateOf(false) }
    val shown = if (onlyNew) all.filter { it.isNew } else all
    // Topic order as on ELMS; Drive folder contents right under their folder.
    val bySection = shown.filter { it.parentKey == null || shown.none { p -> p.key == it.parentKey } }.groupBy { it.section }

    Scaffold(
        topBar = {
            BackTopBar(course?.name ?: "Course", onBack) {
                IconButton(onClick = { elms.downloadAll(courseId) }) {
                    Icon(Icons.Filled.Download, contentDescription = "Download all files")
                }
                IconButton(onClick = { elms.markAllSeen(courseId) }) {
                    Icon(Icons.Filled.DoneAll, contentDescription = "Mark all as seen")
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val column = Modifier.fillMaxWidth().widthIn(max = 900.dp)
            item {
                Row(column.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !onlyNew, onClick = { onlyNew = false }, label = { Text("All (${all.size})") })
                    FilterChip(selected = onlyNew, onClick = { onlyNew = true }, label = { Text("New (${all.count { it.isNew }})") })
                }
                Text(
                    "Files are saved to ${graph.platform.files.rootLabel}/${ElmsRepository.ROOT_FOLDER}/" +
                        ElmsRepository.folderName(course, courseId),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = column.padding(horizontal = 16.dp),
                )
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (onlyNew) "Nothing new in this course." else "No files found in this course.",
                        modifier = column.padding(24.dp),
                    )
                }
            }
            bySection.forEach { (section, items) ->
                item(key = "section:$section") {
                    Text(
                        section,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = column.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items.forEach { item ->
                    item(key = item.key) {
                        ItemRow(item, elms.downloading, column, indent = false, onClick = { elms.onItemClick(item) }, onBrowser = { elms.openInBrowser(item) })
                    }
                    if (item.kind == ItemKind.DRIVE_FOLDER) {
                        val children = shown.filter { it.parentKey == item.key }
                        items(children, key = { it.key }) { child ->
                            ItemRow(child, elms.downloading, column, indent = true, onClick = { elms.onItemClick(child) }, onBrowser = { elms.openInBrowser(child) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: ElmsItem,
    downloading: Set<String>,
    modifier: Modifier,
    indent: Boolean,
    onClick: () -> Unit,
    onBrowser: () -> Unit,
) {
    Box(modifier) {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick).padding(start = if (indent) 24.dp else 0.dp),
            leadingContent = { Icon(item.icon(), contentDescription = null) },
            headlineContent = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(item.subtitle(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            overlineContent = if (item.isNew) {
                { Badge(containerColor = MaterialTheme.colorScheme.primary) { Text(if (item.updated) "UPDATED" else "NEW") } }
            } else null,
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when {
                        item.key in downloading -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                        item.download == DownloadState.DOWNLOADED -> Icon(Icons.Filled.CheckCircle, "Downloaded", tint = MaterialTheme.colorScheme.primary)
                        item.download == DownloadState.PRIVATE -> Icon(Icons.Filled.Lock, "Private on Google Drive")
                        item.download == DownloadState.FAILED -> Icon(Icons.Filled.ErrorOutline, "Download failed", tint = MaterialTheme.colorScheme.error)
                        item.isDownloadable || item.kind == ItemKind.DRIVE_FOLDER -> Icon(Icons.Filled.Download, "Download")
                    }
                    IconButton(onClick = onBrowser) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in browser")
                    }
                }
            },
        )
    }
    HorizontalDivider(modifier.padding(start = 72.dp))
}

private fun ElmsItem.icon(): ImageVector {
    val name = (fileName ?: title).lowercase()
    return when {
        kind == ItemKind.DRIVE_FOLDER -> Icons.Filled.Folder
        kind == ItemKind.LINK -> Icons.Filled.Link
        exportExtension == "xlsx" || name.endsWith(".xlsx") || name.endsWith(".xls") || name.endsWith(".csv") -> Icons.Filled.TableChart
        name.endsWith(".pdf") || exportExtension == "pdf" && url.contains("document") -> Icons.Filled.PictureAsPdf
        name.endsWith(".ppt") || name.endsWith(".pptx") || url.contains("presentation") -> Icons.Filled.Slideshow
        name.endsWith(".doc") || name.endsWith(".docx") || name.endsWith(".txt") -> Icons.Filled.Description
        name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") -> Icons.Filled.Image
        else -> Icons.Filled.InsertDriveFile
    }
}

private fun ElmsItem.subtitle(): String = buildList {
    when (kind) {
        ItemKind.FILE -> add(fileName?.substringAfterLast('.', "")?.uppercase()?.ifBlank { null } ?: "File")
        ItemKind.DRIVE_FILE -> add("Google Drive")
        ItemKind.DRIVE_FOLDER -> add("Google Drive folder")
        ItemKind.LINK -> add("Link")
    }
    // Inside buildList, plain `size` would be the list's size.
    this@subtitle.size.formatBytes().takeIf { it.isNotEmpty() }?.let(::add)
    when (download) {
        DownloadState.DOWNLOADED -> add("Saved")
        DownloadState.PRIVATE -> add("Private: open in browser")
        DownloadState.FAILED -> add("Download failed, tap to retry")
        DownloadState.NONE -> if (isDownloadable) add("Tap to download")
    }
}.joinToString(" · ")
