@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.luna.hifi

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

internal val Background: Color get() = LunaPalette.background

internal val Panel: Color get() = LunaPalette.panel

internal val PanelLight: Color get() = LunaPalette.panelLight

internal val Accent = LunaAccent

internal val MainText = Color(0xFFF4F6F8)

internal val MutedText = Color(0xFF929BA8)

@Composable
internal fun LunaTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Accent,
        onPrimary = Background,
        secondary = Accent,
        background = Background,
        surface = Panel,
        onBackground = MainText,
        onSurface = MainText
    )
    MaterialTheme(colorScheme = colors, content = content)
}
