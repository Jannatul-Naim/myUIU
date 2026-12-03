package com.myuiu.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Orange = Color(0xFFF36F21)
private val OrangeDark = Color(0xFFFFB68F)

private val LightColors = lightColorScheme(
    primary = Color(0xFFB04A00),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCA),
    onPrimaryContainer = Color(0xFF390C00),
    secondary = Color(0xFF765849),
    secondaryContainer = Color(0xFFFFDBCA),
    tertiary = Color(0xFF00658E),
    tertiaryContainer = Color(0xFFC6E7FF),
    background = Color(0xFFFFFBFF),
    surface = Color(0xFFFFFBFF),
)

private val DarkColors = darkColorScheme(
    primary = OrangeDark,
    onPrimary = Color(0xFF5C1A00),
    primaryContainer = Color(0xFF833500),
    onPrimaryContainer = Color(0xFFFFDBCA),
    secondary = Color(0xFFE6BEAC),
    secondaryContainer = Color(0xFF5D4033),
    tertiary = Color(0xFF82CFFF),
    tertiaryContainer = Color(0xFF004C6C),
)

/** UIU brand orange, for accents that should stay the same in both themes. */
val BrandOrange = Orange

@Composable
fun MyUiuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
