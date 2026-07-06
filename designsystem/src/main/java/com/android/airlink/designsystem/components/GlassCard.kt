package com.android.airlink.designsystem.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.GlassBorder
import com.android.airlink.designsystem.theme.GlassSurface

/**
 * Frosted glass surface card.
 * Used for containers that sit on top of the gradient background.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    backgroundColor: Color = GlassSurface,
    borderColor: Color = GlassBorder,
    blurRadius: Float = 50f,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.glass(
            shape = shape,
            backgroundColor = backgroundColor,
            borderColor = borderColor,
            blurRadius = blurRadius
        ),
        content = content
    )
}
