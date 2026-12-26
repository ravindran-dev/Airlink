package com.android.airlink.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.R

private val Sora = FontFamily(Font(R.font.sora_semibold, FontWeight.SemiBold))
private val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold)
)

private fun sora(size: Int, line: Int, spacing: Double = -0.01) = TextStyle(
    fontFamily = Sora,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.em,
    // Lines of similar length, instead of one word left over on the last line.
    lineBreak = LineBreak.Heading,
    // Equal-width digits, so changing numbers don't shake.
    fontFeatureSettings = "tnum"
)

private fun onest(size: Int, line: Int, weight: Int = 400) = TextStyle(
    fontFamily = Onest,
    fontWeight = FontWeight(weight),
    fontSize = size.sp,
    lineHeight = line.sp,
    fontFeatureSettings = "tnum"
)

internal val AirLinkTypography = Typography(
    displayLarge = sora(88, 92, -0.04),
    displayMedium = sora(64, 68, -0.04),
    displaySmall = sora(44, 55),
    headlineLarge = sora(32, 40),
    headlineMedium = sora(30, 38),
    headlineSmall = sora(26, 33),
    titleLarge = sora(24, 30),
    titleMedium = onest(18, 24, 600),
    titleSmall = onest(16, 22, 600),
    bodyLarge = onest(16, 24),
    bodyMedium = onest(14, 20),
    bodySmall = onest(13, 18),
    labelLarge = onest(17, 22, 600),
    labelMedium = onest(13, 16, 500),
    labelSmall = onest(13, 16, 500)
)
