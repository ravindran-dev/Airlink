package com.android.airlink.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.AccentPurple
import com.android.airlink.designsystem.theme.AccentBlue
import androidx.compose.ui.graphics.Brush

@Composable
fun AirLinkRadar(
    modifier: Modifier = Modifier,
    pulseCount: Int = 3,
    animationDurationMs: Int = 3000,
    content: @Composable () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "RadarPulse")
    
    val pulseAnimations = (0 until pulseCount).map { index ->
        val delay = index * (animationDurationMs / pulseCount)
        
        val scale by infiniteTransition.animateFloat(
            initialValue = 0.0f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(animationDurationMs, delayMillis = delay, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "Scale_$index"
        )
        
        val alpha by infiniteTransition.animateFloat(
            initialValue = 0.8f,
            targetValue = 0.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(animationDurationMs, delayMillis = delay, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "Alpha_$index"
        )
        Pair(scale, alpha)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxRadius = size.minDimension / 2.0f
            
            pulseAnimations.forEach { (scale, alpha) ->
                drawCircle(
                    brush = Brush.verticalGradient(colors = listOf(AccentPurple, AccentBlue)),
                    alpha = alpha,
                    radius = maxRadius * scale,
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = AccentBlue.copy(alpha = alpha * 0.15f),
                    radius = maxRadius * scale
                )
            }
        }
        content()
    }
}
