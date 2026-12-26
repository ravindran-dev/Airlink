package com.android.airlink.designsystem.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Where the file is on its way from one phone to the other. */
enum class FlightPhase {
    /** Halfway through the top edge, so that one file seems to lie across both phones. */
    AT_EDGE,
    /** On to the other phone. */
    PASSED,
    /** Back to where it came from. */
    RETURNED
}

private val cardSize = 124.dp
/** For what sticks out of the card. */
private val margin = 28.dp
/** How much of a card at the edge is on this phone. */
private const val VISIBLE = 0.62f
/** Lets the file leave the other phone before it appears on this one. */
private const val HANDOVER_MS = 260L

/**
 * The file that leaves through the top edge of the sender and enters through that of the receiver,
 * if [incoming]. Fills the screen but doesn't take any touches. [phase] is null while there is
 * nothing to show.
 */
@Composable
fun FlyingFile(phase: FlightPhase?, incoming: Boolean, name: String, count: Int, preview: ByteArray?) {
    if (AirLinkTheme.reducedMotion) return
    var isShown by remember { mutableStateOf(false) }
    val picture = remember(preview) { preview?.let(::decodePreview) }

    BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        // All in multiples of the card's height.
        val inside = maxHeight / cardSize * 0.3f
        val edge = VISIBLE - 1f
        val outside = -1.4f
        val y = remember { Animatable(if (incoming) outside else inside) }
        val scale = remember { Animatable(if (incoming) 1f else 0.4f) }
        val stretch = remember { Animatable(0f) }
        val alpha = remember { Animatable(if (incoming) 1f else 0f) }

        LaunchedEffect(phase) {
            when (phase) {
                FlightPhase.AT_EDGE -> {
                    isShown = true
                    if (!incoming) {
                        // Lifted off the screen first, then on to the edge.
                        coroutineScope {
                            launch { alpha.animateTo(1f, tween(140)) }
                            launch { scale.animateTo(1.12f, spring(0.55f, Spring.StiffnessMedium)) }
                            launch { delay(260); scale.animateTo(1f, tween(420, easing = Motion.Emphasized)) }
                            launch { delay(260); y.animateTo(edge, spring(0.72f, 170f)) }
                        }
                    } else {
                        y.animateTo(edge, spring(0.6f, 200f))
                    }
                }
                FlightPhase.PASSED -> {
                    // Also after a rotation in the middle of a transfer, when there is nothing to fly.
                    if (!isShown) return@LaunchedEffect
                    if (incoming) {
                        delay(HANDOVER_MS)
                        coroutineScope {
                            launch { stretch.animateTo(1f, tween(90)); stretch.animateTo(0f, spring(0.4f, 260f)) }
                            launch { y.animateTo(inside, spring(0.68f, 130f)) }
                            launch { scale.animateTo(1.12f, spring(0.6f, 160f)) }
                        }
                        // Down into the sheet, which shows the rest.
                        coroutineScope {
                            launch { y.animateTo(inside * 2.1f, tween(380, easing = Motion.Accelerate)) }
                            launch { scale.animateTo(0.35f, tween(380, easing = Motion.Accelerate)) }
                            launch { alpha.animateTo(0f, tween(160, 220)) }
                        }
                    } else {
                        // A short pull back before it shoots off.
                        y.animateTo(edge + 0.22f, tween(150, easing = Motion.Standard))
                        coroutineScope {
                            launch { stretch.animateTo(1f, tween(200)) }
                            launch { y.animateTo(outside, tween(300, easing = Motion.Accelerate)) }
                        }
                    }
                    isShown = false
                }
                FlightPhase.RETURNED -> {
                    if (!isShown) return@LaunchedEffect
                    coroutineScope {
                        launch { y.animateTo(if (incoming) outside else inside, tween(420, easing = Motion.Emphasized)) }
                        if (!incoming) launch { alpha.animateTo(0f, tween(200, 180)) }
                        if (!incoming) launch { scale.animateTo(0.5f, tween(380)) }
                    }
                    isShown = false
                }
                null -> isShown = false
            }
        }

        if (isShown) {
            val floating by rememberInfiniteTransition(label = "file").animateFloat(
                -1f, 1f, infiniteRepeatable(tween(1_100, easing = Motion.Standard), RepeatMode.Reverse), label = "floating"
            )
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset { IntOffset(0, (y.value * cardSize.toPx() - margin.toPx() + floating * 3.dp.toPx()).roundToInt()) }
                    .graphicsLayer {
                        this.alpha = alpha.value
                        scaleX = scale.value * (1f - 0.16f * stretch.value)
                        scaleY = scale.value * (1f + 0.3f * stretch.value)
                        rotationZ = floating * 1.2f
                    }
                    // While it fades, anything outside the layer would be cut off.
                    .padding(margin)
            ) { FileCard(name, count, picture) }
        }
    }
}

@Composable
private fun FileCard(name: String, count: Int, picture: ImageBitmap?) {
    val colors = AirLinkTheme.colors
    val shape = RoundedCornerShape(26.dp)
    val isApp = name.endsWith(".apk") || name.endsWith(".apks")
    Box(Modifier.size(cardSize), contentAlignment = Alignment.Center) {
        // The other files, behind the first one.
        for (behind in minOf(count - 1, 2) downTo 1) {
            Box(
                Modifier
                    .size(cardSize)
                    .graphicsLayer { rotationZ = if (behind == 1) 7f else -8f }
                    .background(if (behind == 1) colors.linkMid else colors.linkStart, shape)
                    .border(1.dp, colors.background.copy(alpha = 0.4f), shape)
            )
        }
        Box(
            Modifier
                .size(cardSize)
                .shadow(18.dp, shape, ambientColor = colors.linkMid, spotColor = colors.linkMid)
                .clip(shape)
                .background(colors.surfaceHigh)
                .border(1.5.dp, colors.linkMid.copy(alpha = 0.7f), shape),
            contentAlignment = Alignment.Center
        ) {
            if (picture != null && !isApp) {
                Image(picture, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Column(
                    Modifier.padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (picture != null) {
                        Image(picture, contentDescription = null, Modifier.size(60.dp))
                    } else {
                        Icon(fileIcon(name), contentDescription = null, tint = colors.linkText, modifier = Modifier.size(44.dp))
                    }
                    Text(
                        if (isApp) name.substringBeforeLast('.') else name,
                        style = AirLinkTheme.type.bodySmall,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (count > 1) {
            Box(
                Modifier.align(Alignment.BottomEnd).offset(8.dp, 8.dp).size(34.dp).background(colors.text, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(if (count > 99) "99+" else "$count", style = AirLinkTheme.type.titleSmall, color = colors.background, maxLines = 1)
            }
        }
    }
}

/** Null if [bytes], which may come from another phone, aren't a small picture. */
private fun decodePreview(bytes: ByteArray): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..1024 || bounds.outHeight !in 1..1024) return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}
