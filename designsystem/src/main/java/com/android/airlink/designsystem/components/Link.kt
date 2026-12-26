package com.android.airlink.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.AirLinkColors
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion

/** What the link between the two phones shows. Each state only changes which part of it is lit. */
enum class LinkState {
    SEARCHING, NO_PHONE, FAR, CLOSER, TOUCHING, CONNECTING, WAITING, ASKING, TRANSFERRING, SENT, DECLINED, CANCELLED, FAILED
}

/** Where the lit parts end, from 0 (this phone) to 1 (the other phone). */
internal data class LinkEnds(val mine: Float, val theirs: Float)

internal fun linkEnds(state: LinkState, progress: Float): LinkEnds = when (state) {
    LinkState.SEARCHING -> LinkEnds(0.17f, 1f)
    LinkState.NO_PHONE -> LinkEnds(0.08f, 1f)
    LinkState.FAR -> LinkEnds(0.17f, 0.91f)
    LinkState.CLOSER -> LinkEnds(0.39f, 0.64f)
    LinkState.TOUCHING, LinkState.SENT -> LinkEnds(1f, 1f)
    LinkState.CONNECTING -> LinkEnds(0.72f, 1f)
    LinkState.WAITING -> LinkEnds(0f, 1f)
    LinkState.ASKING -> LinkEnds(0.78f, 1f)
    LinkState.TRANSFERRING -> LinkEnds(progress, 1f)
    LinkState.DECLINED -> LinkEnds(0.08f, 0.92f)
    LinkState.CANCELLED -> LinkEnds(progress.coerceIn(0.08f, 0.9f), 1f)
    // Leaves room for the gap and the cross at either end.
    LinkState.FAILED -> progress.coerceIn(0.06f, 0.86f).let { LinkEnds(it, it + BREAK) }
}

private const val BREAK = 0.08f

private fun animationFor(state: LinkState): AnimationSpec<Float> = when (state) {
    LinkState.SEARCHING -> tween(600, easing = Motion.Decelerate)
    LinkState.TOUCHING -> tween(260, easing = Motion.Emphasized)
    LinkState.TRANSFERRING -> tween(250, easing = LinearEasing)
    LinkState.DECLINED, LinkState.CANCELLED -> tween(360, easing = Motion.Accelerate)
    LinkState.FAILED -> tween(160, easing = Motion.Emphasized)
    else -> tween(420, easing = Motion.Emphasized)
}

private class LinkMotion(ends: LinkEnds) {
    val mine = Animatable(ends.mine)
    val theirs = Animatable(ends.theirs)
    val loop = Animatable(0f)
    val cross = Animatable(0f)
}

@Composable
private fun rememberLinkMotion(state: LinkState, progress: Float): LinkMotion {
    val target = linkEnds(state, progress)
    // The first frame starts with nothing reached yet, so the line visibly sets off.
    val motion = remember { LinkMotion(LinkEnds(0f, 1f)) }
    LaunchedEffect(target.mine, state) { motion.mine.animateTo(target.mine, animationFor(state)) }
    LaunchedEffect(target.theirs, state) { motion.theirs.animateTo(target.theirs, animationFor(state)) }
    LaunchedEffect(state) {
        if (state == LinkState.SENT) motion.loop.animateTo(1f, tween(520, 200, Motion.Emphasized)) else motion.loop.snapTo(0f)
    }
    LaunchedEffect(state) {
        if (state == LinkState.FAILED) motion.cross.animateTo(1f, tween(200, 160, Motion.Emphasized)) else motion.cross.snapTo(0f)
    }
    return motion
}

@Composable
private fun rememberBreathing(active: Boolean): State<Float> {
    if (!active || AirLinkTheme.reducedMotion) return remember { mutableFloatStateOf(0.6f) }
    return rememberInfiniteTransition(label = "link").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = Motion.Standard), RepeatMode.Reverse),
        label = "breathing"
    )
}

/** The large link: an S between this phone at the bottom left and the other at the top right. */
@Composable
fun LinkStage(
    state: LinkState,
    progress: Float,
    radius: Dp,
    modifier: Modifier = Modifier,
    /** Beside the upper bend. */
    upper: @Composable BoxScope.() -> Unit,
    /** Beside the lower bend. */
    lower: @Composable BoxScope.() -> Unit
) {
    val motion = rememberLinkMotion(state, progress)
    val breathing = rememberBreathing(state == LinkState.SEARCHING || state == LinkState.WAITING)
    val colors = AirLinkTheme.colors
    BoxWithConstraints(modifier.fillMaxWidth().height(linkStageHeight(radius))) {
        val width = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val r = radius.toPx()
            val top = 36.dp.toPx()
            val bottom = top + 4 * r
            val middle = top + 2 * r
            val edge = 30.dp.toPx()
            val inset = 68.dp.toPx()
            val line = Path().apply {
                moveTo(inset, bottom)
                lineTo(size.width - edge - r, bottom)
                arcTo(Rect(size.width - edge - 2 * r, middle, size.width - edge, bottom), 90f, -180f, false)
                lineTo(edge + r, middle)
                arcTo(Rect(edge, top, edge + 2 * r, middle), 90f, 180f, false)
                lineTo(size.width - inset, top)
            }
            val loopInset = 46.dp.toPx()
            val loop = Path().apply {
                moveTo(loopInset, bottom - 40.dp.toPx())
                arcTo(Rect(loopInset, top, loopInset + 2 * r, top + 2 * r), 180f, 90f, false)
                arcTo(Rect(size.width - loopInset - 2 * r, top, size.width - loopInset, top + 2 * r), 270f, 90f, false)
                arcTo(Rect(size.width - loopInset - 2 * r, bottom - 2 * r, size.width - loopInset, bottom), 0f, 90f, false)
                arcTo(Rect(loopInset, bottom - 2 * r, loopInset + 2 * r, bottom), 90f, 90f, false)
                close()
            }
            val brush = Brush.linearGradient(
                colors.linkColors,
                start = Offset(60.dp.toPx(), bottom),
                end = Offset(size.width - 60.dp.toPx(), top)
            )
            val stroke = 16.dp.toPx() * (radius / 90.dp).coerceIn(0.8f, 1f)
            drawLink(state, line, loop, motion, breathing, brush, stroke, colors)
            val glyph = Size(44.dp.toPx(), 72.dp.toPx())
            drawPhone(Offset(24.dp.toPx(), bottom - glyph.height / 2), glyph, colors, isKnown = true)
            drawPhone(
                Offset(size.width - 24.dp.toPx() - glyph.width, top - glyph.height / 2),
                glyph,
                colors,
                isKnown = state != LinkState.SEARCHING && state != LinkState.NO_PHONE
            )
        }
        Box(
            Modifier.offset(72.dp, 52.dp).width(width - 72.dp - 24.dp).height(radius * 2 - 32.dp),
            contentAlignment = Alignment.CenterStart,
            content = upper
        )
        Box(
            Modifier.offset(24.dp, 36.dp + radius * 2 + 12.dp).width(width - 24.dp - 76.dp).height(radius * 2 - 52.dp),
            contentAlignment = Alignment.CenterStart,
            content = lower
        )
    }
}

fun linkStageHeight(radius: Dp): Dp = radius * 4 + 72.dp

/** The link on a sheet, and wherever the large one doesn't fit. */
@Composable
fun ShortLink(state: LinkState, progress: Float, modifier: Modifier = Modifier) {
    val motion = rememberLinkMotion(state, progress)
    val breathing = rememberBreathing(state == LinkState.SEARCHING || state == LinkState.WAITING)
    val colors = AirLinkTheme.colors
    Canvas(modifier.fillMaxWidth().height(92.dp)) {
        fun x(dp: Int) = dp.dp.toPx()
        val center = size.width / 2
        val low = x(56)
        val high = x(20)
        // Phones sit 3 dp in from the edges.
        val left = x(44)
        val right = size.width - x(44)
        val line = Path().apply {
            moveTo(left, low)
            lineTo(center - x(74), low)
            cubicTo(center - x(30), low, center - x(46), high, center, high)
            cubicTo(center + x(46), high, center + x(30), low, center + x(74), low)
            lineTo(right, low)
        }
        val loop = Path().apply {
            val rect = Rect(x(22), high, size.width - x(22), x(72))
            val r = rect.height
            // From the check mark round and back to it.
            moveTo(center, high)
            lineTo(rect.right - r / 2, high)
            arcTo(Rect(rect.right - r, high, rect.right, rect.bottom), 270f, 180f, false)
            lineTo(rect.left + r / 2, rect.bottom)
            arcTo(Rect(rect.left, high, rect.left + r, rect.bottom), 90f, 180f, false)
            close()
        }
        val brush = Brush.horizontalGradient(colors.linkColors, startX = left, endX = right)
        drawLink(state, line, loop, motion, breathing, brush, 12.dp.toPx(), colors)
        val glyph = Size(x(38), x(62))
        drawPhone(Offset(x(3), x(19)), glyph, colors, isKnown = true)
        drawPhone(
            Offset(size.width - x(3) - glyph.width, x(19)), glyph, colors,
            isKnown = state != LinkState.SEARCHING && state != LinkState.NO_PHONE
        )
        if (state == LinkState.SENT) {
            val shown = ((motion.loop.value - 0.7f) / 0.3f).coerceIn(0f, 1f)
            if (shown > 0f) drawCheck(Offset(center, high), 19.dp.toPx() * shown, colors)
        }
    }
}

private fun DrawScope.drawLink(
    state: LinkState,
    line: Path,
    loop: Path,
    motion: LinkMotion,
    breathing: State<Float>,
    brush: Brush,
    stroke: Float,
    colors: AirLinkColors
) {
    val measure = PathMeasure().apply { setPath(line, false) }
    val length = measure.length
    fun segment(from: Float, to: Float, paint: Brush, alpha: Float = 1f) {
        if (to <= from) return
        val part = Path()
        measure.getSegment(from * length, to * length, part, true)
        drawPath(part, paint, alpha, Stroke(stroke, cap = StrokeCap.Round))
    }

    if (state == LinkState.SENT) {
        val fade = 1f - (motion.loop.value * 2).coerceAtMost(1f)
        if (fade > 0f) segment(0f, 1f, brush, fade)
        val closed = PathMeasure().apply { setPath(loop, true) }
        val part = Path()
        closed.getSegment(0f, closed.length * motion.loop.value, part, true)
        if (motion.loop.value > 0f) drawPath(part, brush, style = Stroke(stroke, cap = StrokeCap.Round))
        return
    }

    val isConnected = state == LinkState.WAITING || state == LinkState.ASKING || state == LinkState.TRANSFERRING
    val isOver = state == LinkState.NO_PHONE || state == LinkState.DECLINED ||
        state == LinkState.CANCELLED || state == LinkState.FAILED
    val lit = if (isOver) SolidColor(colors.outline) else brush
    val mine = motion.mine.value
    val theirs = motion.theirs.value

    when {
        isConnected -> segment(0f, 1f, SolidColor(colors.linkTrack))
        state != LinkState.SEARCHING -> drawPath(
            line,
            colors.linkTrack,
            style = Stroke(
                width = 6.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.01f, 20.4.dp.toPx()))
            )
        )
    }
    segment(0f, mine, lit)
    segment(theirs, 1f, if (state == LinkState.FAILED) SolidColor(colors.linkTrack) else lit)

    val dotRadius = stroke * 0.31f
    when (state) {
        LinkState.SEARCHING -> drawCircle(colors.linkHead, (3 + 3 * breathing.value).dp.toPx(), measure.getPosition(mine * length))
        LinkState.CONNECTING, LinkState.ASKING, LinkState.TRANSFERRING ->
            drawCircle(colors.linkHead, dotRadius, measure.getPosition(mine * length))
        LinkState.WAITING -> {
            val spot = measure.getPosition(WAITING_SPOT * length)
            drawCircle(colors.linkEnd, stroke * (0.65f + 0.35f * breathing.value), spot)
            drawCircle(colors.linkHead, dotRadius, spot)
        }
        LinkState.FAILED -> {
            val scale = motion.cross.value
            if (scale > 0f) drawCross(measure.getPosition((mine + BREAK / 2) * length), stroke * 1.19f * scale, colors)
        }
        else -> Unit
    }
}

private const val WAITING_SPOT = 0.97f

private fun DrawScope.drawCross(center: Offset, radius: Float, colors: AirLinkColors) {
    drawCircle(colors.errorContainer, radius, center)
    drawCircle(colors.error, radius, center, style = Stroke(radius * 0.16f))
    val arm = radius * 0.32f
    val width = radius * 0.19f
    drawLine(colors.error, center + Offset(-arm, -arm), center + Offset(arm, arm), width, StrokeCap.Round)
    drawLine(colors.error, center + Offset(arm, -arm), center + Offset(-arm, arm), width, StrokeCap.Round)
}

private fun DrawScope.drawCheck(center: Offset, radius: Float, colors: AirLinkColors) {
    drawCircle(colors.successContainer, radius, center)
    drawCircle(colors.success, radius, center, style = Stroke(radius * 0.13f))
    val unit = radius / 19f
    val check = Path().apply {
        moveTo(center.x - 8 * unit, center.y)
        lineTo(center.x - 2 * unit, center.y + 6 * unit)
        lineTo(center.x + 9 * unit, center.y - 6 * unit)
    }
    drawPath(check, colors.success, style = Stroke(3.5f * unit, cap = StrokeCap.Round))
}

/** The phone shape at each end of the link. An unknown phone has a dashed outline. */
internal fun DrawScope.drawPhone(topLeft: Offset, glyph: Size, colors: AirLinkColors, isKnown: Boolean) {
    val corner = CornerRadius(glyph.width * 0.27f)
    val stroke = 3.dp.toPx()
    val color: Color = if (isKnown) colors.text else colors.outline
    drawRoundRect(colors.surface, topLeft, glyph, corner)
    drawRoundRect(
        color, topLeft, glyph, corner,
        style = Stroke(
            stroke,
            cap = StrokeCap.Round,
            pathEffect = if (isKnown) null else PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 7.dp.toPx()))
        )
    )
    val center = topLeft.x + glyph.width / 2
    val y = topLeft.y + 9.dp.toPx()
    drawLine(color, Offset(center - 5.dp.toPx(), y), Offset(center + 5.dp.toPx(), y), stroke, StrokeCap.Round)
}
