package com.yapevoz.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val YapePurple = Color(0xFF742384)
val YapePurpleDark = Color(0xFF5B1A69)
val YapeMint = Color(0xFF00B89C)
val YapeMintSoft = Color(0xFFE5F8F5)
val SurfaceLight = Color(0xFFF6F5F8)
val CardWhite = Color(0xFFFFFFFF)
val TextPrimary = Color(0xFF1D1B20)
val TextSecondary = Color(0xFF625B71)
val WarningAmberBg = Color(0xFFFFF4E5)
val WarningAmberText = Color(0xFF8A4B00)

private val YapeColorScheme = lightColorScheme(
    primary = YapePurple,
    onPrimary = Color.White,
    secondary = YapeMint,
    onSecondary = Color.White,
    background = SurfaceLight,
    onBackground = TextPrimary,
    surface = CardWhite,
    onSurface = TextPrimary,
    surfaceVariant = Color(0xFFEDE7F1),
    onSurfaceVariant = TextSecondary
)

@Composable
fun YapeVozTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = YapeColorScheme,
        content = content
    )
}
