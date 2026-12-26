package com.android.airlink.designsystem.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.theme.AirLinkColors
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion
import kotlin.math.hypot
import kotlin.math.sin

/** Starts the wave that runs down the screen from the top edge, where the phones touch. */
class TouchRipple internal constructor() {
    internal var runs by mutableIntStateOf(0)
        private set

    fun start() {
        runs++
    }
}

val LocalTouchRipple = staticCompositionLocalOf { TouchRipple() }

private const val DURATION_MS = 1_300

/** Bends and lights up [content] as the wave passes. Before Android 13 it is only lit up. */
@Composable
fun TouchRippleHost(content: @Composable () -> Unit) {
    val ripple = remember { TouchRipple() }
    val progress = remember { Animatable(1f) }
    val reduced = AirLinkTheme.reducedMotion
    val colors = AirLinkTheme.colors
    LaunchedEffect(ripple.runs) {
        if (ripple.runs == 0 || reduced) return@LaunchedEffect
        progress.snapTo(0f)
        progress.animateTo(1f, tween(DURATION_MS, easing = Motion.Standard))
    }
    val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { WaveShader() }
        Modifier.graphicsLayer {
            val at = progress.value
            renderEffect = if (at < 1f && size.minDimension > 0f) shader.effect(size, density, at, colors) else null
        }
    } else {
        Modifier.drawWithContent {
            drawContent()
            val at = progress.value
            if (at < 1f) {
                val radius = (hypot(size.width / 2, size.height) + 160.dp.toPx()) * at
                val strength = sin(Math.PI * at).toFloat() * 0.5f
                val inner = (1f - 160.dp.toPx() / radius.coerceAtLeast(1f)).coerceIn(0f, 0.98f)
                drawRect(
                    Brush.radialGradient(
                        inner to Color.Transparent,
                        (inner + 1f) / 2 to colors.linkMid.copy(alpha = strength),
                        1f to Color.Transparent,
                        center = Offset(size.width / 2, 0f),
                        radius = radius.coerceAtLeast(1f)
                    )
                )
            }
        }
    }
    Box(Modifier.fillMaxSize().then(effect)) {
        CompositionLocalProvider(LocalTouchRipple provides ripple, content = content)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class WaveShader {
    private val shader = RuntimeShader(SOURCE)

    fun effect(size: Size, density: Float, progress: Float, colors: AirLinkColors): androidx.compose.ui.graphics.RenderEffect {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("progress", progress)
        shader.setFloatUniform("near", colors.linkEnd.red, colors.linkEnd.green, colors.linkEnd.blue)
        shader.setFloatUniform("far", colors.linkStart.red, colors.linkStart.green, colors.linkStart.blue)
        return RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }

    private companion object {
        const val SOURCE = """
            uniform shader content;
            uniform float2 size;
            uniform float density;
            uniform float progress;
            uniform float3 near;
            uniform float3 far;

            half4 main(float2 p) {
                float2 fromTouch = p - float2(size.x * 0.5, 0.0);
                float distance = length(fromTouch);
                float width = 110.0 * density;
                float front = progress * (length(float2(size.x * 0.5, size.y)) + 2.0 * width);
                float x = (distance - front) / width;
                float fade = 1.0 - progress * progress;
                float wave = exp(-x * x) * fade;

                // The screen is pushed outwards in front of the wave and pulled back behind it.
                float2 direction = fromTouch / max(distance, 1.0);
                float push = wave * sin(x * 3.0 + 0.6) * 30.0 * density;
                float2 q = p - direction * push;
                float2 split = direction * wave * 3.0 * density;
                float2 last = size - 1.0;
                half4 here = content.eval(clamp(q, float2(0.0), last));
                half red = content.eval(clamp(q + split, float2(0.0), last)).r;
                half blue = content.eval(clamp(q - split, float2(0.0), last)).b;
                float3 color = float3(red, here.g, blue);

                float glow = exp(-distance / (190.0 * density)) * smoothstep(0.0, 0.12, progress) * (1.0 - smoothstep(0.25, 0.85, progress));
                float3 light = mix(near, far, clamp(0.5 + 0.5 * sin(x * 1.7 + fromTouch.x / size.x * 3.0), 0.0, 1.0));
                color = mix(color, light, wave * 0.5);
                color = mix(color, mix(near, float3(1.0), 0.55), glow * 0.85);
                // A thin bright line on the crest.
                color += exp(-x * x * 14.0) * fade * 0.35;
                return half4(half3(clamp(color, 0.0, 1.0)), 1.0);
            }
        """
    }
}
