package com.leicastyle.camera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val LeicaRed = Color(0xFFE30613)
val LeicaSurface = Color(0xFF121212)
val LeicaCard = Color(0xFF1E1E1E)

private val DarkPalette = darkColorScheme(
    primary = LeicaRed,
    background = Color.Black,
    surface = LeicaSurface,
    onPrimary = Color.White,
    onBackground = Color.White,
    onSurface = Color.White
)

@Composable
fun LeicaStyleCameraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkPalette,
        content = content
    )
}
