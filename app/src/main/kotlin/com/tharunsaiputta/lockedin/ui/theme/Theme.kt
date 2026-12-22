package com.tharunsaiputta.lockedin.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** The core design tokens from plan section 7. Roles, venue accents and fonts arrive with the UI in M4. */
private val LockedInColors = darkColorScheme(
    primary = Color(0xFFF5A524),
    background = Color(0xFF0E1116),
    onBackground = Color(0xFFE6EDF3),
    surface = Color(0xFF161B22),
    onSurface = Color(0xFFE6EDF3),
)

/** The design is dark only. */
@Composable
fun LockedInTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LockedInColors, content = content)
}
