package com.spectrumspotter.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Scheme = darkColorScheme(
    primary = Color(0xFF7CDB8A),
    onPrimary = Color(0xFF0E1412),
    secondary = Color(0xFFF0C14A),
    background = Color(0xFF0E1412),
    surface = Color(0xFF17211C),
    onBackground = Color(0xFFE6F0EA),
    onSurface = Color(0xFFE6F0EA),
    error = Color(0xFFFF8A80),
)

@Composable
fun SpectrumSpotterTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Scheme,
        content = content,
    )
}
