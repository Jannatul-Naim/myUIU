package com.myuiu.ui.elms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myuiu.AppGraph
import com.myuiu.domain.elms.DownloadState
import com.myuiu.domain.elms.ElmsCourse
import com.myuiu.domain.elms.ElmsLibrary
import com.myuiu.domain.elms.ItemKind
import com.myuiu.domain.portal.Portal
import com.myuiu.ui.Screen
import com.myuiu.ui.formatAgo
import com.myuiu.ui.settings.EditLoginDialog

@Composable
fun ElmsScreen(graph: AppGraph, onOpen: (Screen) -> Unit) {
    val elms = graph.elms
    val library = elms.library
    var addLogin by remember { mutableStateOf(false) }
    var showWarnings by remember { mutableStateOf(false) }
    val column = Modifier.fillMaxWidth().widthIn(max = 900.dp)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Row(column, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ELMS Files", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    Text(
                        if (library.lastScan == 0L) "Not scanned yet" else
                            "Last scan ${formatAgo(library.lastScan, graph.platform.nowMillis())} · " +
                                "${library.courses.size} courses · ${library.items.size} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (library.newCount() > 0) {
                    IconButton(onClick = { elms.markAllSeen() }) {
                        Icon(Icons.Filled.DoneAll, contentDescription = "Mark everything as seen")
                    }
                }
                Button(onClick = { elms.startScan() }, enabled = !elms.isScanning) {
                    Icon(Icons.Filled.Sync, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Scan")
                }
            }
        }

        elms.scanProgress?.let { progress ->
            item {
                Card(column) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(progress.message, style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        elms.lastError?.let { error ->
            item {
                Card(column, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(error.message.orEmpty(), color = MaterialTheme.colorScheme.onErrorContainer)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (error.needsLogin) {
                                Button(onClick = { addLogin = true }) { Text("Add ELMS login") }
                            }
                            TextButton(onClick = { elms.lastError = null }) { Text("Dismiss") }
                        }
                    }
                }
            }
        }

        elms.lastSummary?.let { summary ->
            if (!elms.isScanning) item {
                Card(column, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Text(
                        when {
                            summary.newItems == 0 && summary.updatedItems == 0 -> "Scan complete. Nothing new since last time."
                            else -> "Scan complete: ${summary.newItems} new, ${summary.updatedItems} updated."
                        },
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        if (elms.warnings.isNotEmpty() && !elms.isScanning) {
            item {
                OutlinedButton(onClick = { showWarnings = !showWarnings }, modifier = column) {
                    Icon(Icons.Filled.Warning, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("${elms.warnings.size} part(s) of ELMS couldn't be read")
                }
                if (showWarnings) {
                    Text(
                        elms.warnings.joinToString("\n"),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = column.padding(top = 8.dp),
                    )
                }
            }
        }

        if (library.courses.isEmpty() && !elms.isScanning) {
            item {
                Text(
                    "Press Scan to collect every slide, document and Google Drive link from your " +
                        "current trimester's ELMS courses. New files get a NEW badge after each scan." +
                        if (!elms.hasLogin) "\n\nYou'll need your ELMS login saved first." else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = column.padding(vertical = 24.dp),
                )
                if (!elms.hasLogin) {
                    Button(onClick = { addLogin = true }) { Text("Add ELMS login") }
                }
            }
        }

        items(library.courses, key = { it.id }) { course ->
            CourseCard(course, library, modifier = column) { onOpen(Screen.ElmsCourse(course.id)) }
        }
    }

    if (addLogin) {
        EditLoginDialog(
            portal = Portal.ELMS,
            initial = graph.credentials.load(Portal.ELMS),
            onDismiss = { addLogin = false },
            onSave = {
                graph.credentials.save(Portal.ELMS, it)
                addLogin = false
                elms.lastError = null
                elms.startScan()
            },
        )
    }
}

@Composable
private fun CourseCard(course: ElmsCourse, library: ElmsLibrary, modifier: Modifier, onClick: () -> Unit) {
    val items = library.itemsFor(course.id)
    val files = items.count { it.isDownloadable }
    val folders = items.count { it.kind == ItemKind.DRIVE_FOLDER }
    val downloaded = items.count { it.download == DownloadState.DOWNLOADED }
    val new = items.count { it.isNew }
    ElevatedCard(onClick = onClick, modifier = modifier) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(course.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    buildList {
                        add("$files files")
                        if (folders > 0) add("$folders Drive folders")
                        if (downloaded > 0) add("$downloaded downloaded")
                    }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (new > 0) Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("$new NEW", Modifier.padding(4.dp)) }
        }
    }
}
