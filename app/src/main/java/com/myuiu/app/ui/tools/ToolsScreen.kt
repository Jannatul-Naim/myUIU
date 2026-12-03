package com.myuiu.app.ui.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Grade
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.myuiu.app.ui.Routes

private data class Tool(val route: String, val title: String, val description: String, val icon: ImageVector)

private val tools = listOf(
    Tool(
        Routes.CGPA,
        "CGPA Calculator",
        "Add this trimester's courses and see your new CGPA. Supports retakes.",
        Icons.Filled.Calculate,
    ),
    Tool(
        Routes.TARGET,
        "Target CGPA",
        "Find the GPA you need this trimester to reach a goal CGPA.",
        Icons.Filled.Flag,
    ),
    Tool(
        Routes.GRADE_SCALE,
        "Marks to Grade",
        "UIU grading scale, and convert marks out of 100 to a letter grade.",
        Icons.Filled.Grade,
    ),
)

@Composable
fun ToolsScreen(onOpenTool: (String) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                "Tools",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        items(tools) { tool ->
            ElevatedCard(onClick = { onOpenTool(tool.route) }, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    leadingContent = { Icon(tool.icon, contentDescription = null) },
                    headlineContent = { Text(tool.title) },
                    supportingContent = { Text(tool.description) },
                    trailingContent = {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                    },
                )
            }
        }
    }
}
