package com.android.airlink.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.android.airlink.designsystem.theme.AccentBlue
import com.android.airlink.designsystem.theme.AccentCyan
import com.android.airlink.designsystem.theme.AccentPink
import com.android.airlink.designsystem.theme.AccentPurple
import com.android.airlink.designsystem.theme.BackgroundDark
import com.android.airlink.designsystem.theme.BackgroundDarkGradientStart

@Composable
fun GlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "background")
    
    // Animate the positions of the blobs
    val offsetX1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(15000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "offsetX1"
    )

    val offsetY1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(20000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "offsetY1"
    )
    
    val offsetX2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(18000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "offsetX2"
    )

    val offsetY2 by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(22000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ), label = "offsetY2"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(BackgroundDark, BackgroundDarkGradientStart)
                )
            )
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        renderEffect = android.graphics.RenderEffect.createBlurEffect(
                            150f,
                            150f,
                            android.graphics.Shader.TileMode.DECAL
                        ).asComposeRenderEffect()
                    }
                }
        ) {
            val width = size.width
            val height = size.height

            // Blob 1 (Purple/Blue)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AccentPurple.copy(alpha = 0.4f), Color.Transparent),
                    center = Offset(width * offsetX1, height * offsetY1),
                    radius = width * 0.8f
                ),
                radius = width * 0.8f,
                center = Offset(width * offsetX1, height * offsetY1)
            )

            // Blob 2 (Blue)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AccentBlue.copy(alpha = 0.4f), Color.Transparent),
                    center = Offset(width * offsetX2, height * offsetY2),
                    radius = width * 0.7f
                ),
                radius = width * 0.7f,
                center = Offset(width * offsetX2, height * offsetY2)
            )
            
            // Blob 3 (Pink)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(AccentPink.copy(alpha = 0.15f), Color.Transparent),
                    center = Offset(width * (1f - offsetX1), height * (1f - offsetY2)),
                    radius = width * 0.9f
                ),
                radius = width * 0.9f,
                center = Offset(width * (1f - offsetX1), height * (1f - offsetY2))
            )
        }
        
        content()
    }
}
