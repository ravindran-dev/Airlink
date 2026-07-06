package com.android.airlink.designsystem.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.android.airlink.designsystem.theme.AccentBlue
import com.android.airlink.designsystem.theme.AccentCyan
import com.android.airlink.designsystem.theme.AccentPurple
import kotlin.random.Random

@Composable
fun EnergyBridge(
    startPoint: Offset,
    endPoint: Offset,
    isTransferring: Boolean,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bridge_pulse")
    val flowPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flow"
    )

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer {
        renderEffect = android.graphics.RenderEffect.createBlurEffect(
            30f, 30f, android.graphics.Shader.TileMode.DECAL
        ).asComposeRenderEffect()
    }) {
        if (startPoint == Offset.Zero || endPoint == Offset.Zero) return@Canvas

        val path = Path().apply {
            moveTo(startPoint.x, startPoint.y)
            val midX = (startPoint.x + endPoint.x) / 2
            val midY = (startPoint.y + endPoint.y) / 2
            quadraticBezierTo(midX, midY - 100f, endPoint.x, endPoint.y)
        }

        val colors = if (isTransferring) {
            listOf(AccentPurple, AccentCyan, AccentBlue, AccentPurple)
        } else {
            listOf(AccentPurple.copy(alpha = 0.5f), AccentBlue.copy(alpha = 0.5f))
        }

        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = colors,
                start = startPoint,
                end = endPoint
            ),
            style = Stroke(
                width = if (isTransferring) 12f else 6f,
                cap = StrokeCap.Round
            ),
            alpha = 0.8f
        )
    }
}

class Particle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var alpha: Float,
    var size: Float,
    var life: Float,
    val maxLife: Float
)

@Composable
fun ParticleSystem(
    isErupting: Boolean, // True for completion burst
    isFlowing: Boolean, // True for transfer stream
    startPoint: Offset,
    endPoint: Offset,
    modifier: Modifier = Modifier
) {
    var particles by remember { mutableStateOf(listOf<Particle>()) }

    LaunchedEffect(isErupting, isFlowing, startPoint, endPoint) {
        var lastFrameTime = withFrameNanos { it }
        while (true) {
            val frameTime = withFrameNanos { it }
            val dt = (frameTime - lastFrameTime) / 1_000_000_000f
            lastFrameTime = frameTime

            val newParticles = particles.mapNotNull { p ->
                p.x += p.vx * dt
                p.y += p.vy * dt
                p.life -= dt
                p.alpha = (p.life / p.maxLife).coerceIn(0f, 1f)
                if (p.life > 0) p else null
            }.toMutableList()

            if (isFlowing && startPoint != Offset.Zero && endPoint != Offset.Zero) {
                // Spawn flowing particles
                repeat(2) {
                    val angle = Math.atan2((endPoint.y - startPoint.y).toDouble(), (endPoint.x - startPoint.x).toDouble())
                    val speed = Random.nextFloat() * 200f + 100f
                    newParticles.add(
                        Particle(
                            x = startPoint.x + Random.nextFloat() * 40f - 20f,
                            y = startPoint.y + Random.nextFloat() * 40f - 20f,
                            vx = (Math.cos(angle) * speed).toFloat() + Random.nextFloat() * 50f - 25f,
                            vy = (Math.sin(angle) * speed).toFloat() + Random.nextFloat() * 50f - 25f,
                            alpha = 1f,
                            size = Random.nextFloat() * 8f + 4f,
                            life = 2f,
                            maxLife = 2f
                        )
                    )
                }
            }

            if (isErupting) {
                // One time burst
                repeat(5) {
                    val angle = Random.nextFloat() * Math.PI * 2
                    val speed = Random.nextFloat() * 300f + 100f
                    newParticles.add(
                        Particle(
                            x = endPoint.x,
                            y = endPoint.y,
                            vx = (Math.cos(angle) * speed).toFloat(),
                            vy = (Math.sin(angle) * speed).toFloat(),
                            alpha = 1f,
                            size = Random.nextFloat() * 12f + 4f,
                            life = 1.5f,
                            maxLife = 1.5f
                        )
                    )
                }
            }
            particles = newParticles
        }
    }

    Canvas(modifier = modifier.fillMaxSize().graphicsLayer {
        renderEffect = android.graphics.RenderEffect.createBlurEffect(
            8f, 8f, android.graphics.Shader.TileMode.DECAL
        ).asComposeRenderEffect()
    }) {
        particles.forEach { p ->
            drawCircle(
                color = AccentCyan.copy(alpha = p.alpha),
                radius = p.size,
                center = Offset(p.x, p.y)
            )
        }
    }
}
