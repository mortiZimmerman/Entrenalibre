package org.entrenalibre.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Green = Color(0xFF285C4D)
@Composable fun EntrenaLibreTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(colorScheme = if (dark) darkColorScheme(primary = Color(0xFF9DD4BD), secondary = Color(0xFFC5DCCB)) else lightColorScheme(primary = Green, secondary = Color(0xFF527568), background = Color(0xFFF7F8F4)), content = content)
}
