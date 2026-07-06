package com.android.airlink.feature.receive

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.android.airlink.designsystem.components.GlassButton
import com.android.airlink.designsystem.components.GlassCard
import com.android.airlink.designsystem.theme.*
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferStatus

@Composable
fun ReceiveDialog(
    viewModel: ReceiveViewModel
) {
    val job by viewModel.activeReceive.collectAsState()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    job?.let { activeJob ->
        // Auto-open the received files the moment the transfer completes (AirDrop behaviour).
        LaunchedEffect(activeJob.id, activeJob.status) {
            if (activeJob.status == TransferStatus.SUCCESS) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                openReceivedFiles(context, activeJob)
            }
        }

        Dialog(
            onDismissRequest = {
                when (activeJob.status) {
                    TransferStatus.WAITING_FOR_ACCEPT -> viewModel.rejectTransfer(activeJob.id)
                    TransferStatus.TRANSFERRING -> Unit // can't dismiss mid-transfer
                    else -> viewModel.dismiss(activeJob.id)
                }
            },
            properties = DialogProperties(
                dismissOnBackPress = activeJob.status != TransferStatus.TRANSFERRING,
                dismissOnClickOutside = activeJob.status != TransferStatus.TRANSFERRING
            )
        ) {
            GlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .padding(8.dp),
                shape = RoundedCornerShape(32.dp),
                backgroundColor = Color(0xB30B0F19)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (activeJob.status) {
                        TransferStatus.WAITING_FOR_ACCEPT -> AcceptContent(activeJob, viewModel)
                        TransferStatus.TRANSFERRING -> ProgressContent(activeJob)
                        TransferStatus.SUCCESS -> SuccessContent(activeJob, context) { viewModel.dismiss(activeJob.id) }
                        TransferStatus.FAILED -> FailedContent(activeJob) { viewModel.dismiss(activeJob.id) }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun AcceptContent(job: TransferJob, viewModel: ReceiveViewModel) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(colors = listOf(AccentPurple, AccentBlue))),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Default.Share,
            contentDescription = "Incoming",
            tint = TextPrimary,
            modifier = Modifier.size(36.dp)
        )
    }

    Spacer(modifier = Modifier.height(20.dp))

    Text(
        text = "${job.device.name} wants to share",
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        fontSize = 20.sp,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(16.dp))

    HorizontalDivider(color = GlassBorder, thickness = 1.dp)

    Spacer(modifier = Modifier.height(16.dp))

    Text(
        text = "${job.fileNames.size} file${if (job.fileNames.size == 1) "" else "s"} (${formatSize(job.totalSizeBytes)})",
        color = TextPrimary,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    )

    Spacer(modifier = Modifier.height(6.dp))

    Text(
        text = job.fileNames.joinToString(", ").let {
            if (it.length > 60) it.take(60) + "…" else it
        },
        color = TextSecondary,
        fontSize = 14.sp,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(32.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(
            onClick = { viewModel.rejectTransfer(job.id) },
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0x33FFFFFF),
                contentColor = TextPrimary
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1.0f)
                .height(54.dp)
        ) {
            Text("Decline", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Box(modifier = Modifier.weight(1.0f)) {
            GlassButton(
                text = "Accept",
                onClick = { viewModel.acceptTransfer(job.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            )
        }
    }
}

@Composable
private fun ProgressContent(job: TransferJob) {
    val animatedProgress by animateFloatAsState(
        targetValue = job.progress.coerceIn(0.0f, 1.0f),
        label = "ReceiveProgress"
    )

    Text(
        text = "Receiving from ${job.device.name}",
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        fontSize = 20.sp,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(28.dp))

    Box(modifier = Modifier.size(160.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val radius = (size.minDimension - stroke) / 2.0f
            drawCircle(
                color = GlassSurface,
                radius = radius,
                style = Stroke(width = stroke)
            )
            drawArc(
                brush = Brush.sweepGradient(colors = listOf(AccentPurple, AccentCyan, AccentPurple)),
                startAngle = -90.0f,
                sweepAngle = 360.0f * animatedProgress,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(
                    (size.width - radius * 2) / 2.0f,
                    (size.height - radius * 2) / 2.0f
                ),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(CircleShape)
                .background(Brush.verticalGradient(colors = listOf(AccentPurple, AccentBlue))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = "Sender",
                tint = TextPrimary,
                modifier = Modifier.size(48.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(24.dp))

    Text(
        text = "${(job.progress * 100).toInt()}%",
        color = TextPrimary,
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold
    )
    Text(
        text = formatSpeed(job.speedBytesPerSecond),
        color = TextSecondary,
        fontSize = 14.sp
    )
}

@Composable
private fun SuccessContent(job: TransferJob, context: Context, onDone: () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1.0f else 0.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "ReceiveSuccessPop"
    )
    LaunchedEffect(Unit) { shown = true }

    Icon(
        imageVector = Icons.Default.CheckCircle,
        contentDescription = "Received",
        tint = AccentPurple,
        modifier = Modifier
            .size(104.dp)
            .scale(scale)
    )

    Spacer(modifier = Modifier.height(20.dp))

    Text(
        text = "Received ${job.fileNames.size} file${if (job.fileNames.size == 1) "" else "s"}",
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        fontSize = 20.sp
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = "Saved to Downloads",
        color = TextSecondary,
        fontSize = 14.sp
    )

    Spacer(modifier = Modifier.height(32.dp))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Button(
            onClick = onDone,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0x33FFFFFF),
                contentColor = TextPrimary
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .weight(1.0f)
                .height(54.dp)
        ) {
            Text("Done", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Box(modifier = Modifier.weight(1.0f)) {
            GlassButton(
                text = "Open",
                onClick = { openReceivedFiles(context, job) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            )
        }
    }
}

@Composable
private fun FailedContent(job: TransferJob, onDismiss: () -> Unit) {
    Icon(
        imageVector = Icons.Default.Warning,
        contentDescription = "Failed",
        tint = AccentPink,
        modifier = Modifier.size(80.dp)
    )

    Spacer(modifier = Modifier.height(20.dp))

    Text(
        text = "Receive Failed",
        fontWeight = FontWeight.Bold,
        color = TextPrimary,
        fontSize = 20.sp
    )

    Spacer(modifier = Modifier.height(8.dp))

    Text(
        text = job.error ?: "The connection was interrupted",
        color = AccentPink,
        fontSize = 14.sp,
        textAlign = TextAlign.Center
    )

    Spacer(modifier = Modifier.height(32.dp))

    GlassButton(
        text = "Close",
        onClick = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
    )
}

/**
 * Opens the received files just like AirDrop does: a single file opens directly in its viewer,
 * multiple files open the Downloads screen.
 */
private fun openReceivedFiles(context: Context, job: TransferJob) {
    val uris = job.receivedUris.mapNotNull { raw ->
        runCatching { Uri.parse(raw) }.getOrNull()
    }
    val single = uris.singleOrNull()

    try {
        if (single != null && single.scheme == "content") {
            val mime = context.contentResolver.getType(single) ?: "*/*"
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(single, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } else {
            openDownloads(context)
        }
    } catch (e: Exception) {
        // No app can handle this type — show it in Downloads instead
        openDownloads(context)
    }
}

private fun openDownloads(context: Context) {
    try {
        context.startActivity(
            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
    }
}

private fun formatSpeed(bytesPerSec: Double): String {
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return String.format("%.1f MB/s", mb)
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt()
    val pre = "KMGTPE"[exp - 1]
    return String.format("%.1f %sB", bytes / Math.pow(1024.0, exp.toDouble()), pre)
}
