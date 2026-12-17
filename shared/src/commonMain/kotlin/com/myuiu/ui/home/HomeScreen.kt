package com.myuiu.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.EventSeat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myuiu.AppGraph
import com.myuiu.domain.portal.Portal
import com.myuiu.domain.portal.PortalRequest
import com.myuiu.ui.Screen
import com.myuiu.ui.Tab

fun Portal.icon(): ImageVector = when (this) {
    Portal.UCAM -> Icons.Filled.School
    Portal.UCAM_CLOUD -> Icons.Filled.Cloud
    Portal.ELMS -> Icons.AutoMirrored.Filled.MenuBook
    Portal.WEBSITE -> Icons.Filled.Language
}

private data class QuickAction(val title: String, val icon: ImageVector, val badge: Int = 0, val onClick: () -> Unit)

@Composable
fun HomeScreen(graph: AppGraph, onOpen: (Screen) -> Unit, onSwitchTab: (Tab) -> Unit) {
    val credentials = graph.credentials
    val newFiles = graph.elms.library.newCount()
    val actions = listOf(
        QuickAction("Section Selection", Icons.Filled.EventSeat) {
            onOpen(Screen.Portal(PortalRequest(Portal.UCAM_CLOUD, Portal.SECTION_SELECTION_URL, "Section Selection")))
        },
        QuickAction("ELMS Files", Icons.Filled.FolderOpen, newFiles) { onSwitchTab(Tab.ELMS) },
        QuickAction("CGPA Calculator", Icons.Filled.Calculate) { onOpen(Screen.Cgpa) },
        QuickAction("Target CGPA", Icons.Filled.Flag) { onOpen(Screen.TargetCgpa) },
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 340.dp),
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    "myUIU",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    "Your UIU portals and tools in one place",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                actions.forEach { action ->
                    QuickActionCard(action, Modifier.weight(1f).widthIn(max = 220.dp))
                }
            }
        }

        items(Portal.entries) { portal ->
            PortalCard(
                portal = portal,
                hasSavedLogin = portal.supportsLogin && credentials.loginFor(portal) != null,
                onClick = { onOpen(Screen.Portal(PortalRequest(portal))) },
            )
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "Unofficial student app. Not affiliated with United International University.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun PortalCard(portal: Portal, hasSavedLogin: Boolean, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(48.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(portal.icon(), contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(portal.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    portal.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasSavedLogin) {
                    AssistChip(
                        onClick = onClick,
                        label = { Text("Signs in automatically") },
                        leadingIcon = {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize))
                        },
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionCard(action: QuickAction, modifier: Modifier) {
    Card(
        onClick = action.onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(action.icon, contentDescription = null)
                if (action.badge > 0) {
                    Spacer(Modifier.width(6.dp))
                    Badge { Text("${action.badge} new") }
                }
            }
            Spacer(Modifier.size(8.dp))
            Text(action.title, style = MaterialTheme.typography.labelLarge, minLines = 2, maxLines = 2)
        }
    }
}
