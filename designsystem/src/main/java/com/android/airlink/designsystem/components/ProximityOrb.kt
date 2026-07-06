package com.android.airlink.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.AccentBlue
import com.android.airlink.designsystem.theme.AccentCyan
import com.android.airlink.designsystem.theme.AccentPurple

@Composable
fun ProximityOrb(
    isLocal: Boolean,
    isPulsing: Boolean,
    pulseSpeed: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (isPulsing) 1.05f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween((1000 / pulseSpeed).coerceAtLeast(100f).toInt(), easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val baseColor = if (isLocal) AccentPurple else AccentBlue
    val glowColor = if (isLocal) AccentCyan else AccentPurple

    Box(
        modifier = modifier
            .size(120.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .glass(
                shape = CircleShape,
                backgroundColor = baseColor.copy(alpha = 0.6f),
                borderColor = glowColor.copy(alpha = 0.8f),
                blurRadius = 80f
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Person,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(48.dp)
        )
    }
}
