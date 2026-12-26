package com.android.airlink.feature.history

import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.components.BottomSheet
import com.android.airlink.designsystem.components.DestructiveButton
import com.android.airlink.designsystem.components.EmptyState
import com.android.airlink.designsystem.components.FileRow
import com.android.airlink.designsystem.components.FilterChip
import com.android.airlink.designsystem.components.IconAction
import com.android.airlink.designsystem.components.LocalTabBarSpace
import com.android.airlink.designsystem.components.ScreenHeader
import com.android.airlink.designsystem.components.SecondaryButton
import com.android.airlink.designsystem.components.SectionLabel
import com.android.airlink.designsystem.components.fileIcon
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.model.TransferStatus
import com.android.airlink.domain.model.isAppFile
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt

private enum class HistoryFilter(val label: String, val direction: TransferDirection?) {
    ALL("All", null), SENT("Sent", TransferDirection.SEND), RECEIVED("Received", TransferDirection.RECEIVE)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryTab(viewModel: HistoryViewModel) {
    val loaded by viewModel.historyRecords.collectAsState()
    val records = loaded.orEmpty()
    val context = LocalContext.current
    var askToClear by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    // Only one row at a time shows its Delete button.
    var swiped by rememberSaveable { mutableStateOf<String?>(null) }

    val shown = remember(records, filter) { records.filter { filter.direction == null || it.direction == filter.direction } }
    val groups = remember(shown) { groupByDate(shown) }
    fun transferred(direction: TransferDirection) = formatSize(
        records.filter { it.direction == direction && it.status == TransferStatus.SUCCESS }.sumOf { it.fileSize }
    )

    Column(Modifier.fillMaxSize()) {
        ScreenHeader("History", Modifier.padding(top = 4.dp)) {
            if (records.isNotEmpty()) IconAction(AirLinkIcons.ClearAll, "Clear history", { askToClear = true })
        }
        // Scrolls when large text makes the filters wider than the screen.
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryFilter.entries.forEach { FilterChip(it.label, filter == it) { filter = it } }
        }
        when {
            // Still reading; an empty screen now would flash "Nothing here yet".
            loaded == null -> Unit
            shown.isEmpty() -> EmptyState(
                AirLinkIcons.History,
                when (filter) {
                    HistoryFilter.ALL -> "Nothing here yet"
                    HistoryFilter.SENT -> "No sent files"
                    HistoryFilter.RECEIVED -> "No received files"
                },
                when (filter) {
                    HistoryFilter.ALL -> "Files you send and receive will be listed here."
                    HistoryFilter.SENT -> "Files you send will be listed here."
                    HistoryFilter.RECEIVED -> "When someone sends you a file, you can open it from here."
                },
                Modifier.padding(horizontal = 24.dp).padding(top = 120.dp)
            )
            else -> LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = LocalTabBarSpace.current)) {
                item(key = "totals") {
                    Row(
                        Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(32.dp)
                    ) {
                        Total("Sent", transferred(TransferDirection.SEND))
                        Total("Received", transferred(TransferDirection.RECEIVE))
                    }
                }
                groups.forEach { (day, items) ->
                    item(key = "day-$day") { SectionLabel(day, Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp)) }
                    items(items, key = { it.id }) { record ->
                        SwipeToDelete(
                            isOpen = swiped == record.id,
                            onOpenChange = { open -> if (open) swiped = record.id else if (swiped == record.id) swiped = null },
                            onDelete = { viewModel.deleteRecord(record.id) },
                            modifier = Modifier.animateItem()
                        ) { HistoryRow(record, onOpen = { if (isAppFile(record.fileName)) viewModel.installApp(record) else openRecord(context, record) }, onDelete = { viewModel.deleteRecord(record.id) }) }
                    }
                }
            }
        }
    }

    BottomSheet(value = Unit.takeIf { askToClear }, onDismiss = { askToClear = false }) {
        Text("Clear all history?", style = AirLinkTheme.type.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            "This removes the list only. Files you received stay in Downloads.",
            style = AirLinkTheme.type.bodyLarge,
            color = AirLinkTheme.colors.textSecondary,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Keep", { askToClear = false }, Modifier.weight(1f))
            DestructiveButton("Clear history", {
                viewModel.clearHistory()
                askToClear = false
            }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Total(label: String, value: String) {
    Column {
        Text(label, style = AirLinkTheme.type.bodyMedium, color = AirLinkTheme.colors.textSecondary)
        Text(value, style = AirLinkTheme.type.titleLarge)
    }
}

@Composable
private fun HistoryRow(record: TransferRecord, onOpen: () -> Unit, onDelete: () -> Unit) {
    val colors = AirLinkTheme.colors
    val context = LocalContext.current
    val isSent = record.direction == TransferDirection.SEND
    val canOpen = record.status == TransferStatus.SUCCESS && record.storagePath.isNotBlank()
    val time = remember(record.timestamp) { DateFormat.getTimeFormat(context).format(Date(record.timestamp)) }
    val (icon, text) = when (record.status) {
        TransferStatus.SUCCESS ->
            if (isSent) AirLinkIcons.ArrowUp to "Sent to ${record.deviceName}"
            else AirLinkIcons.ArrowDown to "Received from ${record.deviceName}"
        TransferStatus.REJECTED -> AirLinkIcons.Blocked to "Declined, ${record.deviceName}"
        TransferStatus.CANCELLED -> AirLinkIcons.Close to "Cancelled, ${record.deviceName}"
        else -> AirLinkIcons.Error to "Failed, ${record.deviceName}"
    }
    FileRow(
        name = record.fileName,
        detail = text,
        modifier = Modifier
            .clickable(enabled = canOpen, onClickLabel = "Open", role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) {
                customActions = listOf(CustomAccessibilityAction("Delete from history") { onDelete(); true })
            }
            .padding(horizontal = 24.dp),
        minHeight = 60.dp,
        // A failed transfer lists several names; the first one decides.
        icon = fileIcon(record.fileName.substringBefore(", ")),
        detailIcon = icon,
        detailColor = if (record.status == TransferStatus.FAILED) colors.error else colors.textSecondary
    ) {
        Text(
            "${formatSize(record.fileSize)}\n$time",
            style = AirLinkTheme.type.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.End
        )
    }
}

private val deleteWidth = 96.dp

@Composable
private fun SwipeToDelete(
    isOpen: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = AirLinkTheme.colors
    val width = with(LocalDensity.current) { deleteWidth.toPx() }
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(if (isOpen) -width else 0f) }
    LaunchedEffect(isOpen) { offset.animateTo(if (isOpen) -width else 0f) }

    Box(modifier.fillMaxWidth()) {
        if (offset.value < 0f) {
            Column(
                Modifier
                    .matchParentSize()
                    .background(colors.errorContainer),
                horizontalAlignment = Alignment.End
            ) {
                Column(
                    Modifier
                        .width(deleteWidth)
                        .fillMaxHeight()
                        .clickable(role = Role.Button, onClick = onDelete)
                        // Screen readers get the same action on the row itself.
                        .clearAndSetSemantics { },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(AirLinkIcons.Delete, contentDescription = null, tint = colors.error, modifier = Modifier.size(24.dp))
                    Text("Delete", style = AirLinkTheme.type.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.error)
                }
            }
        }
        Box(
            Modifier
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .background(if (offset.value < 0f) colors.surfaceHigh else colors.background)
                .draggable(
                    rememberDraggableState { delta ->
                        scope.launch { offset.snapTo((offset.value + delta).coerceIn(-width, 0f)) }
                    },
                    Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val open = if (kotlin.math.abs(velocity) > 800f) velocity < 0 else offset.value < -width / 2
                        onOpenChange(open)
                        offset.animateTo(if (open) -width else 0f)
                    }
                )
        ) { content() }
    }
}

/** Opens a received file, or the Downloads screen if nothing can show it. */
private fun openRecord(context: Context, record: TransferRecord) {
    val uri = Uri.parse(record.storagePath)
    try {
        val type = context.contentResolver.getType(uri)
        if (type == null && uri.scheme == ContentResolver.SCHEME_CONTENT) {
            return Toast.makeText(context, "That file was moved or deleted", Toast.LENGTH_SHORT).show()
        }
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, type ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        // No app opens this type, or it was saved by an older version of Android.
        try {
            context.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app can open that file", Toast.LENGTH_SHORT).show()
        }
    }
}

internal fun groupByDate(
    records: List<TransferRecord>,
    now: Calendar = Calendar.getInstance(),
    formatDate: (Long) -> String = { DateFormat.format("d MMMM yyyy", Date(it)).toString() }
): List<Pair<String, List<TransferRecord>>> {
    // Calendar arithmetic, so "yesterday" is right on 1 January too.
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }

    fun isSameDay(a: Calendar, b: Calendar) =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

    return records
        .sortedByDescending { it.timestamp }
        .groupBy { record ->
            val day = (now.clone() as Calendar).apply { timeInMillis = record.timestamp }
            when {
                isSameDay(day, now) -> "Today"
                isSameDay(day, yesterday) -> "Yesterday"
                else -> formatDate(record.timestamp)
            }
        }
        .toList()
}

