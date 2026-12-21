package com.here.maptilegeometrykotlin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = SlateBlue,
    secondary = DeepTeal,
    background = Mist,
    surface = Mist,
    onPrimary = Mist,
    onSecondary = Mist,
    onBackground = Ink,
    onSurface = Ink
)

@Composable
fun GeometryDemoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
