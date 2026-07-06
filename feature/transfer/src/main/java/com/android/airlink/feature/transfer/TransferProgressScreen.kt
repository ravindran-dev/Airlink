package com.android.airlink.feature.transfer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.components.*
import com.android.airlink.designsystem.theme.*
import com.android.airlink.domain.model.TransferStatus

@Composable
fun TransferProgressScreen(
    viewModel: TransferViewModel,
    onNavigateBack: () -> Unit
) {
    val job by viewModel.currentJob.collectAsState()
    val awaitingBump by viewModel.awaitingBump.collectAsState()
    val awaitingContact by viewModel.awaitingContact.collectAsState()
    val targetRssi by viewModel.targetRssi.collectAsState()
    val targetDeviceName by viewModel.targetDeviceName.collectAsState()
    val bumpTriggered by viewModel.bumpTriggered.collectAsState()
    val bumpMissed by viewModel.bumpMissed.collectAsState()
    val haptic = LocalHapticFeedback.current

    // Flash overlay on bump
    var flashCount by remember { mutableIntStateOf(0) }
    LaunchedEffect(bumpTriggered) {
        if (bumpTriggered) {
            flashCount++
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            viewModel.consumeBumpTrigger()
        }
    }

    // Derive animation step from backend state
    val step by remember(awaitingBump, awaitingContact, targetRssi, job?.status) {
        derivedStateOf {
            when {
                awaitingBump || awaitingContact -> {
                    val rssi = targetRssi ?: -100
                    when {
                        rssi >= -55 -> 4  // Very close
                        rssi >= -70 -> 3  // Getting closer
                        else -> 2         // Waiting
                    }
                }
                job != null -> when (job!!.status) {
                    TransferStatus.PENDING, TransferStatus.PREPARING -> 5
                    TransferStatus.WAITING_FOR_ACCEPT -> 6
                    TransferStatus.ACCEPTED, TransferStatus.TRANSFERRING -> 8
                    TransferStatus.SUCCESS -> 10
                    TransferStatus.FAILED, TransferStatus.CANCELLED -> 11
                    else -> 5
                }
                else -> 1
            }
        }
    }

    // Haptic on key transitions
    LaunchedEffect(step) {
        when (step) {
            5, 10 -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    GlassBackground {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            // Flash overlay
            GlassFlash(trigger = flashCount, modifier = Modifier.fillMaxSize())

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
            ) {
                Spacer(modifier = Modifier.weight(0.3f))

                // Phase: Awaiting bump (steps 2-4)
                if (step in 2..4) {
                    GlassRipple(
                        color = AccentPurple,
                        modifier = Modifier.size(280.dp)
                    ) {
                        ProximityOrb(
                            isLocal = true,
                            isPulsing = step >= 3,
                            pulseSpeed = if (step >= 4) 2f else 1f
                        )
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    Text(
                        text = if (awaitingContact) "Touch phones to send"
                        else "Bring the phones together",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = when {
                            targetRssi == null -> "Searching for a nearby device…"
                            (targetRssi ?: -100) >= -55 ->
                                if (awaitingContact) "${targetDeviceName ?: "A device"} is right here — touch to send!"
                                else "Almost touching — tap them together!"
                            (targetRssi ?: -100) >= -70 ->
                                if (awaitingContact) "${targetDeviceName ?: "A device"} detected — getting closer…"
                                else "Getting closer…"
                            else -> "Move the phones closer"
                        },
                        color = TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )

                    // Transient hint when a bump fired but no device was close enough to identify
                    AnimatedVisibility(visible = bumpMissed) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "No device close enough — move right next to it and try again",
                                color = AccentPink,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(40.dp))

                    GlassButton(
                        text = "Send Now",
                        onClick = { viewModel.sendNow() },
                        modifier = Modifier.width(200.dp)
                    )
                }

                // Phase: Connecting (steps 5-6)
                if (step in 5..6) {
                    AirLinkRadar(
                        modifier = Modifier.size(220.dp),
                        pulseCount = 3,
                        animationDurationMs = 2200
                    ) {
                        ProximityOrb(
                            isLocal = false,
                            isPulsing = true,
                            pulseSpeed = 1f
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = if (step == 5) "Connecting to ${job?.device?.name ?: "device"}…"
                        else "Waiting for ${job?.device?.name ?: "device"}…",
                        color = TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(32.dp))

                    GlassButton(
                        text = "Cancel",
                        onClick = { job?.let { viewModel.cancelTransfer(it.id) } },
                        modifier = Modifier.width(180.dp)
                    )
                }

                // Phase: Transferring (step 8)
                if (step == 8) {
                    val activeJob = job!!
                    val animatedProgress by animateFloatAsState(
                        targetValue = activeJob.progress.coerceIn(0f, 1f),
                        label = "progress"
                    )

                    // Progress ring around orb
                    Box(
                        modifier = Modifier.size(220.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Breathing glow
                        val infiniteTransition = rememberInfiniteTransition(label = "glow")
                        val glowAlpha by infiniteTransition.animateFloat(
                            initialValue = 0.1f,
                            targetValue = 0.3f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(900),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "glowAlpha"
                        )

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val stroke = 10.dp.toPx()
                            val radius = (size.minDimension - stroke) / 2f

                            // Glow halo
                            drawCircle(
                                color = AccentPurple.copy(alpha = glowAlpha),
                                radius = radius + stroke
                            )
                            // Track
                            drawCircle(
                                color = GlassSurface,
                                radius = radius,
                                style = Stroke(width = stroke)
                            )
                            // Progress arc
                            drawArc(
                                brush = Brush.sweepGradient(
                                    colors = listOf(AccentPurple, AccentCyan, AccentPurple)
                                ),
                                startAngle = -90f,
                                sweepAngle = 360f * animatedProgress,
                                useCenter = false,
                                topLeft = androidx.compose.ui.geometry.Offset(
                                    (size.width - radius * 2) / 2f,
                                    (size.height - radius * 2) / 2f
                                ),
                                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }

                        ProximityOrb(
                            isLocal = false,
                            isPulsing = true,
                            pulseSpeed = 1.5f
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = "${(activeJob.progress * 100).toInt()}%",
                        color = TextPrimary,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sending to ${activeJob.device.name}",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "${formatSpeed(activeJob.speedBytesPerSecond)} • ${formatTime(activeJob.timeRemainingSeconds)}",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )

                    // File list
                    if (activeJob.fileNames.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(16.dp))
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 80.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                activeJob.fileNames.take(3).forEach { name ->
                                    Text(
                                        text = name,
                                        color = TextPrimary,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                }
                                if (activeJob.fileNames.size > 3) {
                                    Text(
                                        text = "+${activeJob.fileNames.size - 3} more",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    GlassButton(
                        text = "Cancel",
                        onClick = { viewModel.cancelTransfer(activeJob.id) },
                        modifier = Modifier.width(180.dp)
                    )
                }

                // Phase: Success (step 10)
                if (step == 10) {
                    val activeJob = job!!

                    GlassRipple(
                        color = AccentCyan,
                        modifier = Modifier.size(200.dp)
                    ) {
                        AnimatedVisibility(
                            visible = true,
                            enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn()
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Success",
                                tint = AccentCyan,
                                modifier = Modifier.size(80.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = "Transfer Complete",
                        color = TextPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Sent ${activeJob.fileNames.size} file${if (activeJob.fileNames.size != 1) "s" else ""} to ${activeJob.device.name}",
                        color = TextSecondary,
                        fontSize = 14.sp
                    )

                    Spacer(modifier = Modifier.height(40.dp))

                    GlassButton(
                        text = "Done",
                        onClick = onNavigateBack,
                        modifier = Modifier.width(180.dp)
                    )
                }

                // Phase: Failed / Cancelled (step 11)
                if (step == 11) {
                    val activeJob = job!!
                    val isFailed = activeJob.status == TransferStatus.FAILED

                    Icon(
                        imageVector = Icons.Default.Error,
                        contentDescription = if (isFailed) "Failed" else "Cancelled",
                        tint = if (isFailed) AccentPink else TextSecondary,
                        modifier = Modifier.size(80.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = if (isFailed) "Transfer Failed" else "Transfer Cancelled",
                        color = TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (isFailed) {
                        Text(
                            text = activeJob.error ?: "Connection lost",
                            color = AccentPink,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(40.dp))

                    GlassButton(
                        text = "Close",
                        onClick = onNavigateBack,
                        modifier = Modifier.width(180.dp)
                    )
                }

                // Step 1: Initial (no job yet)
                if (step == 1) {
                    Text(
                        text = "Preparing…",
                        color = TextSecondary,
                        fontSize = 16.sp
                    )
                }

                Spacer(modifier = Modifier.weight(0.3f))
            }
        }
    }
}

private fun formatSpeed(bytesPerSec: Double): String {
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return if (mb >= 1) String.format("%.1f MB/s", mb)
    else String.format("%.0f KB/s", bytesPerSec / 1024.0)
}

private fun formatTime(seconds: Long): String {
    if (seconds <= 0) return "—"
    val m = seconds / 60
    val s = seconds % 60
    return String.format("%02d:%02d left", m, s)
}
