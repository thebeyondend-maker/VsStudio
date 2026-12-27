package com.mobileide.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val dark = darkColorScheme(
    primary = Color(0xFF4DA3FF), background = Color(0xFF1E1E1E),
    surface = Color(0xFF1E1E1E), surfaceContainerLow = Color(0xFF252526),
)

enum class AppTheme(val title: String, val colors: androidx.compose.material3.ColorScheme) {
    DARK("Dark+", dark),
    AMOLED("AMOLED Black", dark.copy(background = Color.Black, surface = Color.Black, surfaceContainerLow = Color(0xFF0A0A0A))),
    MIDNIGHT("Midnight Purple", dark.copy(primary = Color(0xFFBB86FC), background = Color(0xFF141021),
        surface = Color(0xFF141021), surfaceContainerLow = Color(0xFF1C1630))),
    LIGHT("Light", lightColorScheme()),
}
