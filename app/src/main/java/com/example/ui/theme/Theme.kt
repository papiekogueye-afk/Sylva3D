package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SylvaColorScheme = darkColorScheme(
    primary = EmeraldAccent,
    onPrimary = Color(0xFF042213),
    primaryContainer = EmeraldDim,
    onPrimaryContainer = TextPrimary,
    secondary = AmberSolar,
    onSecondary = Color(0xFF281A00),
    tertiary = CyanTech,
    error = CrimsonDanger,
    onError = Color.White,
    background = ForestVoid,
    onBackground = TextPrimary,
    surface = ForestVoid,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFF132A20),
    onSurfaceVariant = TextSecondary,
    outline = ForestBorder
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SylvaColorScheme,
        typography = Typography,
        content = content
    )
}
