package com.android.airlink.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme

/** The one main action of a screen. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = AirLinkTheme.colors
    if (enabled) {
        BaseButton(text, onClick, modifier, icon, colors.primaryBrush, colors.onPrimary)
    } else {
        // Not available yet: a dashed outline, so it doesn't rely on colour alone.
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawRoundRect(
                        color = colors.outline,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(28.dp.toPx()),
                        style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
                    )
                }
                .semantics(mergeDescendants = true) { disabled() }
                .padding(horizontal = 24.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(text, style = AirLinkTheme.type.labelLarge, color = colors.textSecondary, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = AirLinkTheme.colors
    BaseButton(text, onClick, modifier, icon, SolidColor(colors.surfaceHigh), colors.text)
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = AirLinkTheme.colors
    BaseButton(
        text, onClick, modifier, icon, SolidColor(Color.Transparent), colors.text,
        border = BorderStroke(1.5.dp, colors.outline)
    )
}

@Composable
fun DestructiveButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    BaseButton(
        text, onClick, modifier, null, SolidColor(colors.error),
        if (colors.isDark) colors.background else colors.surface
    )
}

@Composable
private fun BaseButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier,
    icon: ImageVector?,
    background: Brush,
    content: Color,
    border: BorderStroke? = null,
    minHeight: Dp = 56.dp,
    padding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    style: TextStyle = AirLinkTheme.type.labelLarge,
    fill: Boolean = true
) {
    val shape = RoundedCornerShape(28.dp)
    Row(
        modifier = modifier
            .then(if (fill) Modifier.fillMaxWidth() else Modifier)
            .clip(shape)
            .background(background)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = minHeight)
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(22.dp))
        Text(text, style = style, color = content, textAlign = TextAlign.Center)
    }
}

/** A small tonal button for the end of a row. */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    BaseButton(
        text, onClick, modifier, null, SolidColor(colors.surfaceHigh), colors.text,
        minHeight = 48.dp,
        padding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        style = AirLinkTheme.type.titleSmall,
        fill = false
    )
}

@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null
) {
    val colors = AirLinkTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = AirLinkTheme.type.labelLarge, color = colors.linkText, textAlign = TextAlign.Center)
        if (trailingIcon != null) {
            Icon(trailingIcon, contentDescription = null, tint = colors.linkText, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun IconAction(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = description, tint = AirLinkTheme.colors.text, modifier = Modifier.size(24.dp))
    }
}

/** The large control at the foot of the Send screen, where the link starts. */
@Composable
fun SendControl(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector = AirLinkIcons.ArrowUp
) {
    val colors = AirLinkTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(44.dp))
            .background(colors.primaryBrush)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 88.dp)
            .padding(start = 32.dp, end = 28.dp, top = 10.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = AirLinkTheme.type.titleLarge.copy(fontSize = 22.sp, lineHeight = 28.sp), color = colors.onPrimary)
            Text(
                subtitle,
                style = AirLinkTheme.type.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onPrimary
            )
        }
        Icon(icon, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(30.dp))
    }
}
