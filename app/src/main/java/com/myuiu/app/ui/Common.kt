package com.myuiu.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.text.style.TextOverflow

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

fun Double.format2(): String = String.format(java.util.Locale.US, "%.2f", this)

fun Double.formatCredits(): String =
    if (this % 1.0 == 0.0) this.toLong().toString() else String.format(java.util.Locale.US, "%.1f", this)
