package com.myuiu.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.abs
import kotlin.math.round

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = actions,
    )
}

/** Parses user input like "3.5" or "3,5"; returns null for blank or invalid text. */
fun String.toDecimalOrNull(): Double? = trim().replace(',', '.').toDoubleOrNull()

/** 3.6657 -> "3.67" (locale-independent). */
fun Double.format2(): String {
    val r = round(this * 100).toLong()
    val sign = if (r < 0) "-" else ""
    val a = abs(r)
    return "$sign${a / 100}.${(a % 100).toString().padStart(2, '0')}"
}

/** 39.0 -> "39", 4.5 -> "4.5". */
fun Double.formatCredits(): String {
    if (this % 1.0 == 0.0) return toLong().toString()
    val r = round(this * 10).toLong()
    return "${r / 10}.${abs(r % 10)}"
}

/** 1536000 -> "1.5 MB". */
fun Long.formatBytes(): String = when {
    this <= 0 -> ""
    this < 1024 -> "$this B"
    this < 1024 * 1024 -> "${(this / 1024.0).formatOneDecimal()} KB"
    this < 1024L * 1024 * 1024 -> "${(this / (1024.0 * 1024)).formatOneDecimal()} MB"
    else -> "${(this / (1024.0 * 1024 * 1024)).formatOneDecimal()} GB"
}

private fun Double.formatOneDecimal(): String {
    val r = round(this * 10).toLong()
    return if (r % 10 == 0L) "${r / 10}" else "${r / 10}.${r % 10}"
}

/** "just now", "5 min ago", "3 h ago", "2 days ago". */
fun formatAgo(thenMillis: Long, nowMillis: Long): String {
    if (thenMillis <= 0) return "never"
    val min = (nowMillis - thenMillis) / 60_000
    return when {
        min < 1 -> "just now"
        min < 60 -> "$min min ago"
        min < 60 * 24 -> "${min / 60} h ago"
        else -> "${min / (60 * 24)} days ago"
    }
}
