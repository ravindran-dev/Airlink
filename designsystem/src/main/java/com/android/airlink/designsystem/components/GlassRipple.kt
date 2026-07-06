package com.android.airlink.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun GlassRipple(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    content: @Composable () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "ripple")
    
    // Ripple 1
    val radius1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "radius1"
    )
    val alpha1 by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ), label = "alpha1"
    )

    // Ripple 2 (Delayed)
    val radius2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing, delayMillis = 1000),
            repeatMode = RepeatMode.Restart
        ), label = "radius2"
    )
    val alpha2 by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing, delayMillis = 1000),
            repeatMode = RepeatMode.Restart
        ), label = "alpha2"
    )

    // Ripple 3 (Delayed)
    val radius3 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing, delayMillis = 2000),
            repeatMode = RepeatMode.Restart
        ), label = "radius3"
    )
    val alpha3 by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(3000, easing = LinearEasing, delayMillis = 2000),
            repeatMode = RepeatMode.Restart
        ), label = "alpha3"
    )

    Box(
        // Every call site passes its own explicit size; don't force 300dp on top of it
        // (that was silently overriding e.g. the 260dp requested on the discovery screen).
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.width / 2f
            
            drawCircle(
                color = color.copy(alpha = alpha1),
                radius = maxRadius * radius1,
                center = center
            )
            drawCircle(
                color = color.copy(alpha = alpha2),
                radius = maxRadius * radius2,
                center = center
            )
            drawCircle(
                color = color.copy(alpha = alpha3),
                radius = maxRadius * radius3,
                center = center
            )
        }
        
        content()
    }
}
