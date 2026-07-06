package com.android.airlink.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.GlassBorder
import com.android.airlink.designsystem.theme.GlassHighlight
import com.android.airlink.designsystem.theme.GlassSurface

/**
 * Applies a premium glassmorphism effect to a composable: a soft drop shadow for lift, a
 * top-brightened fill (like light catching the surface of glass), and a border that glows bright
 * at the top edge and fades toward the bottom — mimicking a specular highlight on curved glass.
 *
 * True backdrop blur isn't applied per-panel (that would blur this composable's own text/icon
 * content too); instead [GlassBackground] pre-blurs the animated color field behind everything,
 * so these translucent panels already read as frosted glass.
 */
fun Modifier.glass(
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundColor: Color = GlassSurface,
    borderColor: Color = GlassBorder,
    blurRadius: Float = 50f
): Modifier = composed {
    val topFill = backgroundColor.copy(alpha = (backgroundColor.alpha + 0.10f).coerceAtMost(1f))
    val topBorder = if (borderColor == GlassBorder) GlassHighlight else borderColor.copy(alpha = (borderColor.alpha + 0.35f).coerceAtMost(1f))
    val bottomBorder = borderColor.copy(alpha = borderColor.alpha * 0.55f)

    this
        .shadow(
            elevation = 12.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = 0.20f),
            spotColor = Color.Black.copy(alpha = 0.30f)
        )
        .graphicsLayer {
            this.shape = shape
            clip = true
        }
        .background(
            brush = Brush.verticalGradient(colors = listOf(topFill, backgroundColor)),
            shape = shape
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(colors = listOf(topBorder, bottomBorder)),
            shape = shape
        )
        .clip(shape)
}
