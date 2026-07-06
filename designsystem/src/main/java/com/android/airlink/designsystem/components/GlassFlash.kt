package com.android.airlink.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.android.airlink.designsystem.theme.AccentPurple

/**
 * iOS-AirDrop-style "glass flash": a quick white bloom plus a diagonal shine band sweeping across
 * the screen. Increment [trigger] to play it once (0 plays nothing).
 */
@Composable
fun GlassFlash(
    trigger: Int,
    modifier: Modifier = Modifier
) {
    // 0 -> 1 over the flash duration; >= 1 renders nothing.
    val progress = remember { Animatable(1.0f) }

    LaunchedEffect(trigger) {
        if (trigger > 0) {
            progress.snapTo(0.0f)
            progress.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing)
            )
        }
    }

    val p = progress.value
    if (p < 1.0f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            // 1. Full-screen bloom that fades out fast
            drawRect(color = Color.White.copy(alpha = (1.0f - p) * 0.45f))

            // 2. Soft purple glow that lingers slightly longer than the white bloom
            drawRect(color = AccentPurple.copy(alpha = (1.0f - p) * 0.20f))

            // 3. Diagonal shine band sweeping left -> right across the glass
            val bandWidth = size.width * 0.45f
            val travel = size.width + bandWidth * 2.0f
            val x = -bandWidth + travel * p
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.55f * (1.0f - p * 0.6f)),
                        Color.Transparent
                    ),
                    start = Offset(x, 0.0f),
                    end = Offset(x + bandWidth, size.height)
                )
            )
        }
    }
}
