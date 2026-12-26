package com.android.airlink.designsystem.components

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.backdrop.Backdrop
import com.android.airlink.designsystem.backdrop.drawBackdrop
import com.android.airlink.designsystem.backdrop.effects.blur
import com.android.airlink.designsystem.backdrop.effects.colorControls
import com.android.airlink.designsystem.backdrop.effects.lens
import com.android.airlink.designsystem.backdrop.highlight.Highlight
import com.android.airlink.designsystem.backdrop.shadow.Shadow
import com.android.airlink.designsystem.theme.AirLinkTheme
import kotlin.math.ceil

/** How much of the bottom of the screen the tab bar covers. Lists scroll under it. */
val LocalTabBarSpace = compositionLocalOf { 0.dp }

data class GlassTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon)

private val VerticalMargin = 6.dp
private val CaptureMargin = 24.dp
private const val SURFACE_ALPHA = 0.4f
// The glass is blurred anyway, so it is drawn at a quarter of the size.
private const val RESOLUTION = 0.25f

/** What is on the screen behind the bar, recorded at half size. */
class GlassBarBackdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var barBounds by mutableStateOf(Rect.Zero)
    internal var contentOrigin by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberGlassBarBackdrop(): GlassBarBackdrop {
    val layer = rememberGraphicsLayer()
    return remember(layer) { GlassBarBackdrop(layer) }
}

/** Put this on the content behind the bar. The bar itself has to be outside of it. */
@Composable
fun Modifier.captureForGlassBar(backdrop: GlassBarBackdrop): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    val content = rememberGraphicsLayer()
    val background = AirLinkTheme.colors.background
    return onGloballyPositioned { backdrop.contentOrigin = it.positionInRoot() }.drawWithContent {
        val bounds = backdrop.barBounds
        if (bounds.isEmpty) {
            drawContent()
            return@drawWithContent
        }
        content.record { this@drawWithContent.drawContent() }
        val area = bounds.inflate(CaptureMargin.toPx())
        backdrop.layer.record(size = IntSize(ceil(area.width / 2).toInt(), ceil(area.height / 2).toInt())) {
            drawRect(background)
            scale(0.5f, 0.5f, Offset.Zero) {
                translate(backdrop.contentOrigin.x - area.left, backdrop.contentOrigin.y - area.top) { drawLayer(content) }
            }
        }
        drawLayer(content)
    }
}

/** The height of the bar with its margins, without the system navigation bar. */
@Composable
fun glassTabBarHeight(): Dp = barHeight() + VerticalMargin * 2

@Composable
private fun barHeight(): Dp = maxOf(62.dp, with(LocalDensity.current) { 16.sp.toDp() } + 44.dp)

/** A floating glass capsule. The selection slides to the chosen tab. */
@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBarBackdrop,
    modifier: Modifier = Modifier
) {
    val colors = AirLinkTheme.colors
    val gap = 6.dp
    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 19.dp, vertical = VerticalMargin),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .height(barHeight())
                .onGloballyPositioned { backdrop.barBounds = it.boundsInRoot() }
                .glass(backdrop)
                .border(0.75.dp, if (colors.isDark) Color.Transparent else colors.text.copy(alpha = 0.10f), CircleShape)
                .padding(2.dp)
        ) {
            val width = (maxWidth - gap * (tabs.size - 1)) / tabs.size
            val position by animateDpAsState(
                (width + gap) * selected,
                if (AirLinkTheme.reducedMotion) snap() else spring(dampingRatio = 0.68f, stiffness = 420f),
                label = "tab"
            )
            Box(
                Modifier
                    .offset(x = position + 3.dp)
                    .width(width - 6.dp)
                    .fillMaxHeight()
                    .padding(vertical = 3.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color.White.copy(alpha = 0.14f) else colors.primaryStart.copy(alpha = 0.13f))
                    .border(0.5.dp, if (colors.isDark) Color.White.copy(alpha = 0.12f) else colors.text.copy(alpha = 0.10f), CircleShape)
            )
            Row(Modifier.fillMaxSize().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                tabs.forEachIndexed { index, tab ->
                    TabItem(tab, index == selected, Modifier.weight(1f)) { onSelect(index) }
                }
            }
        }
    }
}

@Composable
private fun TabItem(tab: GlassTab, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(isPressed) { if (isPressed) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    val press by animateFloatAsState(if (isPressed) 1f else 0f, spring(dampingRatio = 0.8f, stiffness = 450f), label = "press")
    val ink = AirLinkTheme.colors.text.copy(alpha = if (isSelected) 1f else 0.72f)
    Column(
        modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = 1f - 0.03f * press
                scaleY = 1f - 0.05f * press
            }
            .clip(CircleShape)
            .selectable(isSelected, interaction, indication = null, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(if (isSelected) tab.selectedIcon else tab.icon, contentDescription = null, tint = ink, modifier = Modifier.size(28.dp))
        Text(
            tab.label,
            style = AirLinkTheme.type.labelMedium.copy(fontSize = 11.sp, lineHeight = 16.sp),
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun Modifier.glass(backdrop: GlassBarBackdrop): Modifier {
    val colors = AirLinkTheme.colors
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return liveGlass(backdrop, colors.surface, colors.isDark)
    // Older versions can't blur what is behind a view.
    val rim = Brush.verticalGradient(
        listOf(Color.White.copy(alpha = if (colors.isDark) 0.24f else 0.75f), Color.White.copy(alpha = 0.04f), Color.White.copy(alpha = 0.12f))
    )
    return shadow(3.dp, CircleShape).background(colors.surface.copy(alpha = 0.95f)).border(0.5.dp, rim, CircleShape)
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
private fun Modifier.liveGlass(backdrop: GlassBarBackdrop, surface: Color, isDark: Boolean): Modifier {
    val density = LocalDensity.current
    val recorded = remember(backdrop) { RecordedBackdrop(backdrop) }
    val blurRadius = with(density) { 8.dp.toPx() } * RESOLUTION
    val lensSize = with(density) { 24.dp.toPx() } * RESOLUTION
    // Dark labels on light glass need a stronger veil: a dark picture behind it would swallow them.
    val veil = if (isDark) SURFACE_ALPHA else SURFACE_ALPHA + (1f - SURFACE_ALPHA) * 0.7f
    return drawBackdrop(
        recorded,
        shape = { CircleShape },
        effects = {
            colorControls(saturation = 1.5f)
            blur(blurRadius)
            // Called once before the size is known, then again when drawing.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && size.isSpecified) {
                lens(refractionHeight = lensSize, refractionAmount = lensSize, depthEffect = true, chromaticAberration = false)
            }
        },
        highlight = { Highlight.Default },
        shadow = { Shadow.Default },
        onDrawSurface = { drawRect(surface.copy(alpha = veil)) },
        backdropScale = RESOLUTION
    )
}

private class RecordedBackdrop(private val source: GlassBarBackdrop) : Backdrop {
    override val isCoordinatesDependent = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        val position = coordinates?.positionInRoot() ?: return
        val margin = with(density) { CaptureMargin.toPx() }
        val offset = source.barBounds.topLeft - Offset(margin, margin) - position
        translate(offset.x, offset.y) { scale(2f, 2f, Offset.Zero) { drawLayer(source.layer) } }
    }
}
