package com.android.airlink.feature.receive

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.android.airlink.designsystem.components.BottomSheet
import com.android.airlink.designsystem.components.ErrorLabel
import com.android.airlink.designsystem.components.FileRow
import com.android.airlink.designsystem.components.FlightPhase
import com.android.airlink.designsystem.components.FlyingFile
import com.android.airlink.designsystem.components.LinkState
import com.android.airlink.designsystem.components.LocalTouchRipple
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.SecondaryButton
import com.android.airlink.designsystem.components.ShortLink
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.format.formatFileCount
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.format.formatSpeed
import com.android.airlink.domain.format.formatTimeLeft
import com.android.airlink.domain.format.summarizeNames
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.model.isAppFile
import kotlinx.coroutines.delay

/** The file needs this long to cross the edge after "Accept". */
private const val FILE_ARRIVES_MS = 300L

/** Shown over whatever screen is open when another phone sends something. */
@Composable
fun ReceiveSheet(viewModel: ReceiveViewModel) {
    val job by viewModel.activeReceive.collectAsState()
    val haptic = LocalHapticFeedback.current
    val status = job?.status
    val ripple = LocalTouchRipple.current
    LaunchedEffect(viewModel) { viewModel.incomingConnections.collect { ripple.start() } }
    LaunchedEffect(job?.id, status) {
        if (status == TransferStatus.WAITING_FOR_ACCEPT || status == TransferStatus.SUCCESS) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (status == TransferStatus.TRANSFERRING) {
            delay(FILE_ARRIVES_MS)
            ripple.start()
        }
    }

    BottomSheet(
        value = job,
        onDismiss = job?.let { current ->
            when (current.status) {
                // Only the buttons answer a request or stop a transfer, never a stray tap.
                TransferStatus.WAITING_FOR_ACCEPT, TransferStatus.TRANSFERRING -> null
                else -> ({ viewModel.dismiss(current.id) })
            }
        },
        overlay = { current ->
            key(current.id) {
                FlyingFile(
                    when (current.status) {
                        TransferStatus.WAITING_FOR_ACCEPT -> if (job == null) FlightPhase.RETURNED else FlightPhase.AT_EDGE
                        TransferStatus.TRANSFERRING, TransferStatus.SUCCESS -> FlightPhase.PASSED
                        else -> FlightPhase.RETURNED
                    },
                    incoming = true, current.fileNames.first(), current.fileNames.size, current.preview
                )
            }
        }
    ) { current ->
        when (current.status) {
            TransferStatus.WAITING_FOR_ACCEPT -> Ask(
                current,
                onDecline = { viewModel.rejectTransfer(current.id) },
                onAccept = { viewModel.acceptTransfer(current.id) }
            )
            TransferStatus.SUCCESS -> Done(current, onInstall = { viewModel.installApps(current) }) { viewModel.dismiss(current.id) }
            TransferStatus.FAILED -> Failed(current) { viewModel.dismiss(current.id) }
            else -> Receiving(current) { viewModel.cancelTransfer(current.id) }
        }
    }
}

@Composable
private fun ColumnScope.Ask(job: TransferJob, onDecline: () -> Unit, onAccept: () -> Unit) {
    ShortLink(LinkState.ASKING, 0f)
    Title("${job.device.name} wants to send you ${formatFileCount(job.fileNames.size)}")
    Body("${formatSize(job.totalSizeBytes)} in total")
    Files(job)
    TwoButtons {
        SecondaryButton("Decline", onDecline, Modifier.weight(1f))
        PrimaryButton("Accept", onAccept, Modifier.weight(1f))
    }
}

@Composable
private fun Receiving(job: TransferJob, onCancel: () -> Unit) {
    ShortLink(LinkState.TRANSFERRING, job.progress)
    Body("Receiving from ${job.device.name}", Modifier.padding(top = 16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            buildAnnotatedString {
                append("${(job.progress * 100).toInt()}")
                withStyle(SpanStyle(fontSize = 0.5.em, letterSpacing = 0.em)) { append("\u200A%") }
            },
            style = AirLinkTheme.type.displayMedium,
            maxLines = 1,
            softWrap = false
        )
        Column(Modifier.weight(1f).padding(start = 16.dp), horizontalAlignment = Alignment.End) {
            if (job.speedBytesPerSecond > 0) {
                Text(formatSpeed(job.speedBytesPerSecond), style = AirLinkTheme.type.titleMedium)
                Text(
                    formatTimeLeft(job.timeRemainingSeconds),
                    style = AirLinkTheme.type.bodyMedium,
                    color = AirLinkTheme.colors.textSecondary,
                    textAlign = TextAlign.End
                )
            }
        }
    }
    val index = job.filesDone.coerceAtMost(job.fileNames.lastIndex)
    FileRow(job.fileNames[index], "File ${index + 1} of ${job.fileNames.size}", Modifier.padding(top = 12.dp))
    SecondaryButton("Cancel", onCancel, Modifier.padding(top = 16.dp))
}

@Composable
private fun ColumnScope.Done(job: TransferJob, onInstall: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val areApps = job.fileNames.all(::isAppFile)
    ShortLink(LinkState.SENT, 1f)
    Title("${formatFileCount(job.fileNames.size)} received")
    Body("From ${job.device.name}. Saved to Downloads.")
    Files(job)
    TwoButtons {
        SecondaryButton("Done", onClose, Modifier.weight(1f))
        PrimaryButton(if (areApps) "Install" else "Open", {
            onClose()
            if (areApps) onInstall() else openReceivedFiles(context, job)
        }, Modifier.weight(1f))
    }
}

@Composable
private fun Failed(job: TransferJob, onClose: () -> Unit) {
    val context = LocalContext.current
    ShortLink(LinkState.FAILED, job.progress)
    ErrorLabel("Not finished", Modifier.padding(top = 16.dp))
    Title(if (job.connectionLost) "The connection was lost" else "Couldn’t receive everything", topPadding = false)
    val left = job.fileNames.size - job.filesDone
    val reason = job.error?.takeIf { !job.connectionLost }?.let { "$it " }.orEmpty()
    Body(
        reason + when {
            job.filesDone == 0 -> "Nothing was saved. Ask ${job.device.name} to send again."
            else -> {
                val saved = job.fileNames.take(job.filesDone)
                "${summarizeNames(saved)} ${if (saved.size == 1) "is" else "are"} in Downloads. " +
                    "${if (left == 1) "The last file" else "The other $left files"} didn’t arrive. " +
                    "Ask ${job.device.name} to send ${if (left == 1) "it" else "them"} again."
            }
        }
    )
    if (job.filesDone == 0) {
        SecondaryButton("Close", onClose, Modifier.padding(top = 24.dp))
    } else {
        TwoButtons {
            SecondaryButton("Close", onClose, Modifier.weight(1f))
            PrimaryButton("Open Downloads", {
                onClose()
                openDownloads(context)
            }, Modifier.weight(1.6f))
        }
    }
}

@Composable
private fun Title(text: String, topPadding: Boolean = true) {
    Text(
        text,
        style = AirLinkTheme.type.headlineSmall,
        modifier = Modifier.padding(top = if (topPadding) 16.dp else 8.dp, bottom = 6.dp).semantics { heading() }
    )
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier) {
    Text(text, style = AirLinkTheme.type.bodyLarge, color = AirLinkTheme.colors.textSecondary, modifier = modifier)
}

/** Takes only the height it needs, and scrolls when the sheet would leave the screen. */
@Composable
private fun ColumnScope.Files(job: TransferJob) {
    LazyColumn(Modifier.weight(1f, fill = false).padding(top = 12.dp)) {
        itemsIndexed(job.fileNames) { index, name ->
            FileRow(name, job.fileSizes.getOrNull(index)?.let { formatSize(it) }.orEmpty())
        }
    }
}

@Composable
private fun TwoButtons(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

/** One file opens in its own app; several open the Downloads screen. */
private fun openReceivedFiles(context: Context, job: TransferJob) {
    val single = job.receivedUris.singleOrNull()?.let(Uri::parse)?.takeIf { it.scheme == "content" }
        ?: return openDownloads(context)
    try {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(single, context.contentResolver.getType(single) ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: ActivityNotFoundException) {
        // Nothing on this phone opens that type of file.
        openDownloads(context)
    }
}

private fun openDownloads(context: Context) {
    try {
        context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "This phone has no Downloads app", Toast.LENGTH_SHORT).show()
    }
}
