package com.android.airlink.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** The bright blues are only for the main action, the live link and the focused field. */
@Immutable
data class AirLinkColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val outline: Color,
    val outlineVariant: Color,
    val text: Color,
    val textSecondary: Color,
    val linkText: Color,
    val primaryStart: Color,
    val primaryEnd: Color,
    val onPrimary: Color,
    val linkTrack: Color,
    val linkStart: Color,
    val linkMid: Color,
    val linkEnd: Color,
    val linkHead: Color,
    val error: Color,
    val errorContainer: Color,
    val success: Color,
    val successContainer: Color,
    val scrim: Color
) {
    val primaryBrush: Brush get() = Brush.horizontalGradient(listOf(primaryStart, primaryEnd))
    val linkColors: List<Color> get() = listOf(linkStart, linkMid, linkEnd)
}

internal val DarkColors = AirLinkColors(
    isDark = true,
    background = Color(0xFF050B24),
    surface = Color(0xFF0D1740),
    surfaceHigh = Color(0xFF18265E),
    outline = Color(0xFF7587C4),
    outlineVariant = Color(0xFF2A3A73),
    text = Color(0xFFEEF3FF),
    textSecondary = Color(0xFFA9B6DC),
    linkText = Color(0xFF8FC7FF),
    primaryStart = Color(0xFF2E8BFF),
    primaryEnd = Color(0xFF1FE4FF),
    onPrimary = Color(0xFF020B26),
    linkTrack = Color(0xFF2B3D7C),
    linkStart = Color(0xFF1F62FF),
    linkMid = Color(0xFF00B0FF),
    linkEnd = Color(0xFF1FEBFF),
    linkHead = Color(0xFFFFFFFF),
    error = Color(0xFFFF9A8A),
    errorContainer = Color(0xFF431A2B),
    success = Color(0xFF8BE7A6),
    successContainer = Color(0xFF123A35),
    scrim = Color(0xFF010412).copy(alpha = 0.72f)
)

internal val LightColors = AirLinkColors(
    isDark = false,
    background = Color(0xFFF5F8FF),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFE0E9FC),
    outline = Color(0xFF6476A8),
    outlineVariant = Color(0xFFC3D0EC),
    text = Color(0xFF07123A),
    textSecondary = Color(0xFF465480),
    linkText = Color(0xFF0B4FD6),
    primaryStart = Color(0xFF0A48F0),
    primaryEnd = Color(0xFF006ED6),
    onPrimary = Color(0xFFFFFFFF),
    linkTrack = Color(0xFFC2D0F0),
    linkStart = Color(0xFF0A3DFF),
    linkMid = Color(0xFF0084F5),
    linkEnd = Color(0xFF00B2E8),
    linkHead = Color(0xFF07123A),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFBE1DD),
    success = Color(0xFF12683C),
    successContainer = Color(0xFFD8F1E0),
    scrim = Color(0xFF07123A).copy(alpha = 0.48f)
)

val LocalAirLinkColors = staticCompositionLocalOf { DarkColors }
