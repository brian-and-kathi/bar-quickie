package com.brian.shoppinglist.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFFE0B15A),
    onPrimary = Color(0xFF1A1408),
    secondary = Color(0xFFC4A484),
    onSecondary = Color(0xFF1A1408),
    background = Color(0xFF12100E),
    surface = Color(0xFF1C1916),
    onBackground = Color(0xFFF3EDE4),
    onSurface = Color(0xFFF3EDE4),
    surfaceVariant = Color(0xFF2A2520),
    onSurfaceVariant = Color(0xFFD4C4B0),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

@Composable
fun ShoppingListTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = MaterialTheme.typography,
        content = content
    )
}
