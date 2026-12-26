package com.android.airlink.feature.transfer

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.android.airlink.designsystem.components.ErrorLabel
import com.android.airlink.designsystem.components.FileRow
import com.android.airlink.designsystem.components.FitText
import com.android.airlink.designsystem.components.FlightPhase
import com.android.airlink.designsystem.components.FlyingFile
import com.android.airlink.designsystem.components.LinkStage
import com.android.airlink.designsystem.components.LinkState
import com.android.airlink.designsystem.components.LocalTouchRipple
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.SecondaryButton
import com.android.airlink.designsystem.components.SentMark
import com.android.airlink.designsystem.components.ShortLink
import com.android.airlink.designsystem.components.TextAction
import com.android.airlink.designsystem.components.TonalButton
import com.android.airlink.designsystem.components.linkStageHeight
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion
import com.android.airlink.domain.format.formatDuration
import com.android.airlink.domain.format.formatFileCount
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.format.formatSpeed
import com.android.airlink.domain.format.formatTimeLeft
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.PickedFile
import com.android.airlink.domain.model.Proximity
import com.android.airlink.domain.model.TransferJob
import com.android.airlink.domain.model.TransferStatus

private enum class Action { SEND_NOW, CHOOSE, NONE_OF_THESE, FIND_AGAIN, CANCEL_TRANSFER, CLOSE, SEND_REMAINING, SEND_MORE }

private enum class ButtonKind { PRIMARY, TONAL, OUTLINED, TEXT }

private data class ScreenButton(val kind: ButtonKind, val text: String, val action: Action, val device: Device? = null)

/** Everything the screen says and shows at one moment. */
private data class Stage(
    val link: LinkState,
    val label: String,
    val name: String,
    val headline: String,
    val body: String = "",
    /** Bold line above [body]. */
    val bodyTitle: String? = null,
    val errorLabel: String? = null,
    val progress: Float = 0f,
    val buttons: List<ScreenButton>,
    /** Two lines about the files, or null to list them. */
    val summary: Pair<String, String>? = null
)

@Composable
fun TransferProgressScreen(
    viewModel: TransferViewModel,
    onClose: () -> Unit,
    onSendMore: (Device) -> Unit
) {
    val job by viewModel.currentJob.collectAsState()
    val bringTogether by viewModel.bringTogether.collectAsState()
    val touched by viewModel.touched.collectAsState()
    val files by viewModel.files.collectAsState()
    val myName by viewModel.myName.collectAsState()

    val waiting = bringTogether
    val current = job
    val stage = when {
        waiting != null -> bringTogetherStage(waiting, files)
        current != null -> transferStage(current, files, touched)
        else -> return
    }

    val preview by viewModel.preview.collectAsState()
    val flight = current?.takeIf { waiting == null && touched }?.let(::flightOf)
    val ripple = LocalTouchRipple.current
    LaunchedEffect(flight) {
        if (flight == FlightPhase.AT_EDGE || flight == FlightPhase.PASSED) ripple.start()
    }
    // Keeps the name readable below the file at the edge.
    val room by animateDpAsState(
        if (flight == FlightPhase.AT_EDGE && !AirLinkTheme.reducedMotion) 52.dp else 0.dp,
        tween(420, easing = Motion.Emphasized), label = "room"
    )

    val haptic = LocalHapticFeedback.current
    LaunchedEffect(stage.link) {
        if (stage.link == LinkState.TOUCHING || stage.link == LinkState.SENT) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    Box(Modifier.fillMaxSize().background(AirLinkTheme.colors.background).padding(top = room)) {
        StageLayout(stage, myName, files, job) { button ->
            when (button.action) {
                Action.CHOOSE -> button.device?.let(viewModel::choose)
                Action.NONE_OF_THESE -> viewModel.noneOfThese()
                Action.SEND_NOW -> viewModel.sendNow()
                Action.FIND_AGAIN -> viewModel.tryFindingAgain()
                Action.CANCEL_TRANSFER -> viewModel.cancelTransfer()
                Action.CLOSE -> onClose()
                Action.SEND_REMAINING -> viewModel.sendRemaining()
                Action.SEND_MORE -> job?.let { onSendMore(it.device) }
            }
        }
    }
    FlyingFile(flight, incoming = false, files.firstOrNull()?.name.orEmpty(), files.size, preview)
}

private fun flightOf(job: TransferJob): FlightPhase = when (job.status) {
    TransferStatus.PENDING, TransferStatus.PREPARING, TransferStatus.WAITING_FOR_ACCEPT -> FlightPhase.AT_EDGE
    TransferStatus.ACCEPTED, TransferStatus.TRANSFERRING, TransferStatus.PAUSED, TransferStatus.SUCCESS -> FlightPhase.PASSED
    TransferStatus.REJECTED, TransferStatus.CANCELLED, TransferStatus.FAILED -> FlightPhase.RETURNED
}

private val sendNowButton = ScreenButton(ButtonKind.TONAL, "Send now, without touching", Action.SEND_NOW)

private fun bringTogetherStage(state: BringTogether, files: List<PickedFile>): Stage {
    // Among several phones, the closest one changes too often to name.
    val name = state.target?.name.takeIf { !state.isOneOfMany }
    val base = Stage(
        link = LinkState.SEARCHING,
        label = "Sending to",
        name = name ?: "Whoever you touch",
        headline = "Bring the phones together",
        summary = describe(files),
        buttons = listOf(sendNowButton, ScreenButton(ButtonKind.TEXT, "Cancel", Action.CLOSE))
    )
    return when {
        state.choices.isNotEmpty() -> base.copy(
            link = LinkState.CLOSER,
            name = "Your choice",
            headline = "Which phone?",
            body = "More than one is close to yours.",
            buttons = state.choices.map { ScreenButton(ButtonKind.TONAL, it.name, Action.CHOOSE, it) } +
                ScreenButton(ButtonKind.TEXT, "None of these", Action.NONE_OF_THESE)
        )
        state.missed -> base.copy(
            link = LinkState.NO_PHONE,
            name = "Whoever you touch",
            headline = "No phone close enough",
            bodyTitle = "Nothing found yet",
            body = "Unlock both phones and hold them back to back.",
            buttons = listOf(ScreenButton(ButtonKind.PRIMARY, "Try again", Action.FIND_AGAIN)) + base.buttons
        )
        state.proximity == null -> base.copy(
            bodyTitle = if (name == null) "Looking for a phone" else "Looking for $name",
            body = if (name == null) "Hold yours near any phone with AirLink open." else "Open AirLink on it and hold the phones together."
        )
        state.proximity == Proximity.FURTHER_AWAY -> base.copy(
            link = LinkState.FAR,
            headline = "Move closer",
            bodyTitle = if (name == null) "Phones are nearby" else "$name is nearby",
            body = if (name == null) "Touch the one you want to send to." else "Bring the phones together until they touch."
        )
        else -> base.copy(
            link = LinkState.CLOSER,
            headline = "Nearly there",
            bodyTitle = if (state.proximity == Proximity.VERY_CLOSE) "Tap them together" else "Getting closer",
            body = "Keep going until they touch."
        )
    }
}

private fun transferStage(job: TransferJob, files: List<PickedFile>, touched: Boolean): Stage {
    val name = job.device.name
    val total = maxOf(job.fileNames.size, files.size)
    val left = total - job.filesDone
    val base = Stage(
        link = LinkState.CONNECTING,
        label = "Sending to",
        name = name,
        headline = "Connecting",
        body = "Keep the phones within a few steps of each other.",
        buttons = listOf(ScreenButton(ButtonKind.OUTLINED, "Cancel", Action.CANCEL_TRANSFER))
    )
    val close = ScreenButton(ButtonKind.TEXT, "Done", Action.CLOSE)
    val again = ScreenButton(
        ButtonKind.PRIMARY,
        when {
            job.filesDone == 0 -> "Send again"
            left == 1 -> "Send the last one"
            else -> "Send the other $left"
        },
        Action.SEND_REMAINING
    )
    val outcome = if (job.filesDone == 0) describe(files) else arrived(job)
    return when (job.status) {
        TransferStatus.PENDING, TransferStatus.PREPARING -> if (!touched) base else base.copy(
            link = LinkState.TOUCHING,
            headline = "Phones linked",
            bodyTitle = "Connecting",
            body = "You can move them apart a little."
        )
        TransferStatus.WAITING_FOR_ACCEPT -> base.copy(
            link = LinkState.WAITING,
            headline = "Waiting for them to accept",
            body = "They’ll see your name and the file list."
        )
        TransferStatus.ACCEPTED, TransferStatus.TRANSFERRING, TransferStatus.PAUSED -> base.copy(
            link = LinkState.TRANSFERRING,
            headline = "",
            progress = job.progress,
            bodyTitle = if (job.speedBytesPerSecond > 0) formatSpeed(job.speedBytesPerSecond) else "Starting",
            body = if (job.speedBytesPerSecond > 0) formatTimeLeft(job.timeRemainingSeconds) else ""
        )
        TransferStatus.SUCCESS -> base.copy(
            link = LinkState.SENT,
            label = "Sent to",
            headline = "Sent",
            body = "${formatFileCount(job.fileNames.size)}, ${formatSize(job.totalSizeBytes)}\nin ${formatDuration(job.elapsedMs)}",
            summary = summary(job.fileNames),
            buttons = listOf(
                ScreenButton(ButtonKind.PRIMARY, "Done", Action.CLOSE),
                ScreenButton(ButtonKind.TEXT, "Send more to $name", Action.SEND_MORE)
            )
        )
        TransferStatus.REJECTED -> base.copy(
            link = LinkState.DECLINED,
            label = "Not sent",
            headline = "$name declined the files",
            body = "Nothing was sent. You can ask them and try again.",
            summary = outcome,
            buttons = listOf(again, close)
        )
        TransferStatus.CANCELLED -> base.copy(
            link = LinkState.CANCELLED,
            label = "Stopped",
            headline = "You cancelled",
            progress = job.progress,
            body = if (job.filesDone == 0) "Nothing was sent." else "${job.filesDone} of $total files got there before you stopped.",
            summary = outcome,
            buttons = listOf(again, close)
        )
        TransferStatus.FAILED -> base.copy(
            link = LinkState.FAILED,
            label = if (job.progress > 0f) "Not finished" else "Not sent",
            headline = if (job.connectionLost) "The connection was lost" else "Couldn’t send the files",
            errorLabel = if (job.progress > 0f) "Stopped at ${(job.progress * 100).toInt()}%" else "Not sent",
            progress = job.progress,
            body = if (job.connectionLost) "Stay in the same room, then try again." else job.error ?: "Try again.",
            summary = outcome,
            buttons = listOf(
                if (job.filesDone == 0) again.copy(text = "Try again") else again,
                ScreenButton(ButtonKind.TEXT, "Not now", Action.CLOSE)
            )
        )
    }
}

private fun describe(files: List<PickedFile>): Pair<String, String> {
    val sizes = files.map { it.sizeBytes }
    val total = if (null in sizes) "" else ", ${formatSize(sizes.sumOf { it ?: 0 })}"
    return if (files.isEmpty()) "" to "" else "${formatFileCount(files.size)}$total" to files.joinToString { it.name }
}

private fun summary(names: List<String>): Pair<String, String> =
    if (names.size <= 1) names.joinToString() to ""
    else "${names[0]} and ${names.size - 1} more" to names.drop(1).joinToString()

private fun arrived(job: TransferJob): Pair<String, String> {
    val missing = job.fileNames.drop(job.filesDone)
    return "${job.filesDone} of ${job.fileNames.size} files arrived" to "Not sent: ${missing.joinToString()}"
}

@Composable
private fun StageLayout(
    stage: Stage,
    myName: String,
    files: List<PickedFile>,
    job: TransferJob?,
    onAction: (ScreenButton) -> Unit
) {
    val colors = AirLinkTheme.colors
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        val screenHeight = maxHeight
        // What is left for the link after the header, name, files and buttons.
        val taken = 60.dp + 34.dp + (if (stage.summary != null) 84.dp else 150.dp) + (64.dp * stage.buttons.size + 24.dp)
        val radius = ((screenHeight - taken - 72.dp) / 4).coerceAtMost(90.dp)
        // Text no longer fits inside the bends when it is large or the screen is short.
        val isShort = LocalDensity.current.fontScale >= 1.5f || radius < 56.dp || maxWidth < 320.dp

        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 88.dp, top = 8.dp)) {
                Text(stage.label, style = AirLinkTheme.type.bodyMedium, color = colors.textSecondary)
                Text(stage.name, style = AirLinkTheme.type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (isShort) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ShortLink(stage.link, stage.progress)
                    Headline(stage, fits = false)
                    Details(stage, inset = false)
                    stage.summary?.let { FileSummary(it) } ?: files.forEachIndexed { index, file -> TransferFileRow(file, index, job) }
                }
            } else {
                Spacer(Modifier.height((screenHeight - taken - linkStageHeight(radius)).coerceIn(0.dp, 32.dp)))
                LinkStage(
                    stage.link,
                    stage.progress,
                    radius,
                    upper = { Headline(stage, fits = true) },
                    lower = { Details(stage, inset = stage.link == LinkState.SENT) }
                )
                Text(
                    myName,
                    style = AirLinkTheme.type.bodyMedium,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                )
                Box(Modifier.weight(1f).padding(horizontal = 24.dp)) {
                    if (stage.summary != null) {
                        FileSummary(stage.summary, Modifier.padding(top = 10.dp))
                    } else {
                        LazyColumn { itemsIndexed(files) { index, file -> TransferFileRow(file, index, job) } }
                    }
                }
            }
            Buttons(stage.buttons, onAction)
        }
    }
}

@Composable
private fun Headline(stage: Stage, fits: Boolean) {
    val colors = AirLinkTheme.colors
    Column(
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (stage.link == LinkState.TRANSFERRING) {
            val percent = (stage.progress * 100).toInt()
            Text(
                buildAnnotatedString {
                    append("$percent")
                    withStyle(SpanStyle(fontSize = 0.5.em, letterSpacing = 0.em)) { append("\u200A%") }
                },
                style = if (fits) AirLinkTheme.type.displayLarge else AirLinkTheme.type.displayMedium,
                maxLines = 1,
                softWrap = false
            )
            return@Column
        }
        if (stage.link == LinkState.SENT && fits) {
            Box(
                Modifier.padding(top = 24.dp).size(52.dp).background(colors.successContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(AirLinkIcons.Check, contentDescription = null, tint = colors.success, modifier = Modifier.size(34.dp))
            }
        }
        if (stage.errorLabel != null) ErrorLabel(stage.errorLabel)
        val style = when (stage.link) {
            LinkState.SENT -> AirLinkTheme.type.displaySmall
            LinkState.FAILED, LinkState.DECLINED -> AirLinkTheme.type.headlineSmall
            else -> AirLinkTheme.type.headlineMedium
        }
        val heading = Modifier.semantics { heading() }
        if (fits) FitText(stage.headline, style, heading) else Text(stage.headline, style = style, modifier = heading)
    }
}

@Composable
private fun Details(stage: Stage, inset: Boolean) {
    Column(Modifier.padding(start = if (inset) 48.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (stage.bodyTitle != null) {
            Text(
                stage.bodyTitle,
                style = if (stage.link == LinkState.TRANSFERRING) AirLinkTheme.type.headlineSmall else AirLinkTheme.type.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (stage.body.isNotEmpty()) {
            Text(stage.body, style = AirLinkTheme.type.bodyLarge, color = AirLinkTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun FileSummary(text: Pair<String, String>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Text(text.first, style = AirLinkTheme.type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (text.second.isNotEmpty()) {
            Text(
                text.second,
                style = AirLinkTheme.type.bodyMedium,
                color = AirLinkTheme.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TransferFileRow(file: PickedFile, index: Int, job: TransferJob?) {
    val size = job?.fileSizes?.getOrNull(index) ?: file.sizeBytes
    FileRow(file.name, size?.let { formatSize(it) } ?: "Size unknown") {
        if (job?.status != TransferStatus.TRANSFERRING) return@FileRow
        when {
            index < job.filesDone -> SentMark("Sent")
            index == job.filesDone -> Text(
                "${(job.fileProgress(index) * 100).toInt()}%",
                style = AirLinkTheme.type.titleSmall
            )
            else -> Text("Next", style = AirLinkTheme.type.bodyMedium, color = AirLinkTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun Buttons(buttons: List<ScreenButton>, onAction: (ScreenButton) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        buttons.forEach { button ->
            val onClick = { onAction(button) }
            when (button.kind) {
                ButtonKind.PRIMARY -> PrimaryButton(button.text, onClick)
                ButtonKind.TONAL -> TonalButton(button.text, onClick)
                ButtonKind.OUTLINED -> SecondaryButton(button.text, onClick)
                ButtonKind.TEXT -> TextAction(button.text, onClick, Modifier.fillMaxWidth())
            }
        }
    }
}
