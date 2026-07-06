package com.android.airlink.designsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.theme.GlassSurface
import com.android.airlink.designsystem.theme.AccentPurple
import androidx.compose.ui.graphics.Brush
import com.android.airlink.designsystem.theme.TextPrimary
import com.android.airlink.designsystem.theme.TextSecondary

@Composable
fun CircularTransferProgress(
    progress: Float,
    speedBytesPerSecond: Double,
    timeRemainingSeconds: Long,
    modifier: Modifier = Modifier,
    strokeWidth: Dp = 10.dp
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0.0f, 1.0f),
        label = "Progress"
    )

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sizeDim = size.minDimension
            val radius = (sizeDim - strokeWidth.toPx()) / 2.0f
            
            drawCircle(
                color = GlassSurface,
                radius = radius,
                style = Stroke(width = strokeWidth.toPx())
            )
            
            drawArc(
                brush = Brush.sweepGradient(colors = listOf(AccentPurple, AccentPurple, AccentPurple)),
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
            )
        }
        
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${(progress * 100).toInt()}%",
                color = TextPrimary,
                fontSize = 28.sp,
                lineHeight = 36.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatSpeed(speedBytesPerSecond),
                color = TextSecondary,
                fontSize = 12.sp
            )
            Text(
                text = formatTime(timeRemainingSeconds),
                color = TextSecondary,
                fontSize = 12.sp
            )
        }
    }
}

private fun formatSpeed(bytesPerSec: Double): String {
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return String.format("%.1f MB/s", mb)
}

private fun formatTime(seconds: Long): String {
    if (seconds <= 0) return "--:--"
    val m = seconds / 60
    val s = seconds % 60
    return String.format("%02d:%02d remaining", m, s)
}
