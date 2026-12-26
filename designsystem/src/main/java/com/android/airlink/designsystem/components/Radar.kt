package com.android.airlink.designsystem.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion
import kotlin.math.cos
import kotlin.math.sin

/** [ring] is 0 for very close, 1 for nearby and 2 for further away. */
data class RadarPhone(val id: String, val name: String, val description: String, val icon: ImageVector, val ring: Int)

const val RADAR_TURN_MS = 4_000
private const val PING_MS = 1_800
private val RING_FRACTIONS = listOf(85 / 178f, 132 / 178f, 1f)

// Clockwise from the top. Bluetooth gives no direction, so these only keep the names apart, and
// clear of the line to the Send button and the ring labels.
private val ANGLES = listOf(-66f, 62f, -14f, -118f, 104f)

/** Fills its space: the radar at the top, and the line from this phone down to the Send button. */
@Composable
fun Radar(phones: List<RadarPhone>, onPhoneClick: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = AirLinkTheme.colors
    val reduced = AirLinkTheme.reducedMotion
    val turn = if (reduced) {
        remember { mutableFloatStateOf(62f) }
    } else {
        rememberInfiniteTransition(label = "radar").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(RADAR_TURN_MS, easing = LinearEasing)),
            label = "turn"
        )
    }
    // Each phone keeps the place where it first appeared.
    val places = remember { mutableStateMapOf<String, Int>() }
    phones.forEach { phone ->
        if (phone.id !in places) {
            places[phone.id] = generateSequence(0) { it + 1 }.first { it !in places.values }
        }
    }

    BoxWithConstraints(modifier) {
        val radius = min(min((maxWidth - 56.dp) / 2, (maxHeight - 58.dp) / 2), 190.dp).coerceAtLeast(60.dp)
        val centerX = maxWidth / 2
        val centerY = radius + 30.dp
        val hasRoomForLabels = radius >= 130.dp

        Canvas(
            Modifier
                .offset(centerX - radius, centerY - radius)
                .size(radius * 2)
                .graphicsLayer { rotationZ = turn.value }
        ) {
            val r = size.width / 2
            drawCircle(
                Brush.radialGradient(
                    0f to colors.linkMid.copy(alpha = 0.20f),
                    0.58f to colors.linkStart.copy(alpha = 0.07f),
                    1f to colors.linkStart.copy(alpha = 0.03f)
                )
            )
            // Sweep gradients start at 3 o'clock; the arm points up.
            rotate(-90f) {
                drawCircle(
                    Brush.sweepGradient(
                        0f to colors.linkStart.copy(alpha = 0f),
                        215 / 360f to colors.linkStart.copy(alpha = 0f),
                        270 / 360f to colors.linkStart.copy(alpha = 0.10f),
                        330 / 360f to colors.linkMid.copy(alpha = 0.28f),
                        1f to colors.linkEnd.copy(alpha = 0.60f)
                    )
                )
            }
            val tip = Offset(r, 2.dp.toPx())
            drawLine(
                Brush.verticalGradient(colors.linkColors, startY = r, endY = 0f),
                center, tip, 5.dp.toPx(), StrokeCap.Round
            )
            drawCircle(colors.linkEnd, 9.dp.toPx(), tip)
            drawCircle(colors.linkHead, 4.dp.toPx(), tip)
        }

        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(centerX.toPx(), centerY.toPx())
            val r = radius.toPx()
            RING_FRACTIONS.forEach { drawCircle(colors.linkTrack, r * it, c, style = Stroke(1.5.dp.toPx())) }
            for (degrees in 0 until 360 step 5) {
                val isLong = degrees % 30 == 0
                val angle = Math.toRadians(degrees.toDouble())
                val direction = Offset(sin(angle).toFloat(), -cos(angle).toFloat())
                drawLine(
                    if (isLong) colors.outline else colors.linkTrack,
                    c + direction * (r - (if (isLong) 14 else 8).dp.toPx()),
                    c + direction * (r - 2.dp.toPx()),
                    (if (isLong) 2 else 1).dp.toPx(),
                    StrokeCap.Round
                )
            }
            drawLine(
                Brush.verticalGradient(colors.linkColors, startY = size.height, endY = c.y),
                Offset(c.x, size.height + 20.dp.toPx()), c, 12.dp.toPx()
            )
            val glyph = Size(40.dp.toPx(), 66.dp.toPx())
            drawPhone(c - Offset(glyph.width / 2, glyph.height / 2), glyph, colors, isKnown = true)
        }

        if (hasRoomForLabels) {
            listOf("Very close", "Nearby", "Further away").forEachIndexed { ring, label ->
                val distance = radius * RING_FRACTIONS[ring]
                Text(
                    label,
                    style = AirLinkTheme.type.bodySmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .offset(centerX - 56.dp + distance * 0.68f, centerY - 10.dp + distance * 0.74f)
                        .width(112.dp)
                        .clearAndSetSemantics { },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }

        phones.forEach { phone ->
            key(phone.id) {
                val place = places.getValue(phone.id)
                RadarPhoneButton(
                    phone = phone,
                    angle = ANGLES[place % ANGLES.size],
                    radius = radius,
                    centerX = centerX,
                    centerY = centerY,
                    turn = { turn.value },
                    pings = !reduced,
                    onClick = { onPhoneClick(phone.id) }
                )
            }
        }
    }
}

@Composable
private fun RadarPhoneButton(
    phone: RadarPhone,
    angle: Float,
    radius: Dp,
    centerX: Dp,
    centerY: Dp,
    turn: () -> Float,
    pings: Boolean,
    onClick: () -> Unit
) {
    val colors = AirLinkTheme.colors
    val distance by animateDpAsState(
        radius * RING_FRACTIONS[phone.ring], tween(420, easing = Motion.Emphasized), label = "distance"
    )
    val appear = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(420, easing = Motion.Emphasized)) }
    val radians = Math.toRadians(angle.toDouble())
    val width = 132.dp

    Column(
        modifier = Modifier
            .offset(
                x = centerX + distance * sin(radians).toFloat() - width / 2,
                y = centerY - distance * cos(radians).toFloat() - 26.dp
            )
            .width(width)
            .graphicsLayer {
                scaleX = appear.value
                scaleY = appear.value
                alpha = (appear.value - 0.6f) / 0.4f
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .clearAndSetSemantics {
                contentDescription = "Send to ${phone.name}, ${phone.description}"
                role = Role.Button
                onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .drawBehind {
                    if (!pings) return@drawBehind
                    val sinceSweep = ((turn() - angle) % 360f + 360f) % 360f / 360f * RADAR_TURN_MS
                    val ping = sinceSweep / PING_MS
                    if (ping < 1f) {
                        val eased = Motion.Decelerate.transform(ping)
                        drawCircle(
                            colors.linkMid,
                            radius = size.width / 2 * (1f + 0.9f * eased),
                            alpha = 0.7f * (1f - eased),
                            style = Stroke(2.dp.toPx())
                        )
                    }
                }
                .background(colors.surface, CircleShape)
                .border(3.dp, colors.linkMid, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(phone.icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(24.dp))
        }
        Text(
            phone.name,
            style = AirLinkTheme.type.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .widthIn(max = width)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.background.copy(alpha = 0.82f))
                .padding(horizontal = 8.dp)
        )
    }
}
