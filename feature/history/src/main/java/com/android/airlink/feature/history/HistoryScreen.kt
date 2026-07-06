package com.android.airlink.feature.history

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.airlink.designsystem.components.AirLinkRadar
import com.android.airlink.designsystem.components.GlassCard
import com.android.airlink.designsystem.components.GlassBackground
import com.android.airlink.designsystem.theme.*
import com.android.airlink.domain.model.TransferDirection
import com.android.airlink.domain.model.TransferRecord
import com.android.airlink.domain.model.TransferStatus
import kotlinx.coroutines.delay
import java.util.*

private enum class HistoryFilter { ALL, SENT, RECEIVED }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onNavigateBack: () -> Unit
) {
    val records by viewModel.historyRecords.collectAsState()
    val context = LocalContext.current
    var showClearDialog by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }

    val filteredRecords = remember(records, filter) {
        when (filter) {
            HistoryFilter.ALL -> records
            HistoryFilter.SENT -> records.filter { it.direction == TransferDirection.SEND }
            HistoryFilter.RECEIVED -> records.filter { it.direction == TransferDirection.RECEIVE }
        }
    }
    val grouped = remember(filteredRecords) { groupByDate(filteredRecords) }

    val sentCount = remember(records) { records.count { it.direction == TransferDirection.SEND && it.status == TransferStatus.SUCCESS } }
    val receivedCount = remember(records) { records.count { it.direction == TransferDirection.RECEIVE && it.status == TransferStatus.SUCCESS } }
    val totalBytes = remember(records) { records.filter { it.status == TransferStatus.SUCCESS }.sumOf { it.fileSize } }

    GlassBackground {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = "Transfer History",
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = TextPrimary
                            )
                        }
                    },
                    actions = {
                        if (records.isNotEmpty()) {
                            IconButton(onClick = { showClearDialog = true }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Clear History",
                                    tint = AccentPink
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            },
            containerColor = Color.Transparent
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 24.dp)
            ) {
                if (records.isEmpty()) {
                    // Animated empty state
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        AirLinkRadar(
                            modifier = Modifier.size(100.dp),
                            pulseCount = 2,
                            animationDurationMs = 3000
                        ) {}
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "No transfers yet",
                            color = TextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Completed transfers will appear here",
                            color = TextSecondary,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Spacer(modifier = Modifier.height(12.dp))

                        HistoryStatsRow(
                            sentCount = sentCount,
                            receivedCount = receivedCount,
                            totalBytes = totalBytes
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HistoryFilterChip("All", filter == HistoryFilter.ALL) { filter = HistoryFilter.ALL }
                            HistoryFilterChip("Sent", filter == HistoryFilter.SENT) { filter = HistoryFilter.SENT }
                            HistoryFilterChip("Received", filter == HistoryFilter.RECEIVED) { filter = HistoryFilter.RECEIVED }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (filteredRecords.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No transfers in this category",
                                    color = TextSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        } else {
                            var itemIndex = 0
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(vertical = 16.dp)
                            ) {
                                grouped.forEach { (header, groupRecords) ->
                                    item(key = "header_$header") {
                                        Text(
                                            text = header,
                                            color = TextSecondary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                                        )
                                    }
                                    itemsIndexed(groupRecords, key = { _, record -> record.id }) { index, record ->
                                        val currentIdx = itemIndex++
                                        var visible by remember(record.id) { mutableStateOf(false) }
                                        LaunchedEffect(record.id) {
                                            delay(currentIdx * 50L)
                                            visible = true
                                        }
                                        AnimatedVisibility(
                                            visible = visible,
                                            enter = fadeIn() + slideInVertically { it / 3 }
                                        ) {
                                            HistoryItemRow(
                                                record = record,
                                                onOpen = { openHistoryRecord(context, record) },
                                                onDelete = { viewModel.deleteRecord(record.id) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showClearDialog) {
                    AlertDialog(
                        onDismissRequest = { showClearDialog = false },
                        containerColor = GlassSurface,
                        title = { Text("Clear History", color = TextPrimary) },
                        text = { Text("Are you sure you want to permanently delete all transfer history?", color = TextSecondary) },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    viewModel.clearHistory()
                                    showClearDialog = false
                                }
                            ) {
                                Text("Clear", color = AccentPink)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearDialog = false }) {
                                Text("Cancel", color = TextPrimary)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryStatsRow(
    sentCount: Int,
    receivedCount: Int,
    totalBytes: Long
) {
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatItem(value = sentCount.toString(), label = "Sent", color = AccentPurple)
            StatDivider()
            StatItem(value = receivedCount.toString(), label = "Received", color = AccentBlue)
            StatDivider()
            StatItem(value = formatSize(totalBytes), label = "Total", color = AccentCyan)
        }
    }
}

@Composable
private fun StatItem(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(text = label, color = TextSecondary, fontSize = 12.sp)
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(32.dp)
            .background(GlassBorder)
    )
}

@Composable
private fun HistoryFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) AccentBlue.copy(alpha = 0.25f) else GlassSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) AccentBlue else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
fun HistoryItemRow(
    record: TransferRecord,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val isSend = record.direction == TransferDirection.SEND
    val dateString = DateFormat.format("hh:mm a", Date(record.timestamp)).toString()
    val canOpen = record.status == TransferStatus.SUCCESS && record.storagePath.isNotBlank()

    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = canOpen, onClick = onOpen),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isSend) AccentPurple.copy(alpha = 0.2f) else AccentBlue.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSend) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isSend) "Sent" else "Received",
                    tint = if (isSend) AccentPurple else AccentBlue,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.fileName,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    fontSize = 14.sp,
                    maxLines = 1
                )
                Text(
                    text = "${if (isSend) "To" else "From"} ${record.deviceName}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = formatSize(record.fileSize), color = TextSecondary, fontSize = 11.sp)
                    Text(text = "•", color = TextSecondary, fontSize = 11.sp)
                    Text(text = formatSpeed(record.speedBytesPerSecond), color = TextSecondary, fontSize = 11.sp)
                    Text(text = "•", color = TextSecondary, fontSize = 11.sp)
                    Text(text = dateString, color = TextSecondary, fontSize = 11.sp)
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = record.status.name,
                    color = when (record.status) {
                        TransferStatus.SUCCESS -> AccentCyan
                        TransferStatus.FAILED -> AccentPink
                        else -> TextSecondary
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Delete entry",
                    tint = TextSecondary.copy(alpha = 0.6f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onDelete)
                )
            }
        }
    }
}

/** Opens a received file directly, falling back to the system Downloads view. */
private fun openHistoryRecord(context: Context, record: TransferRecord) {
    if (record.storagePath.isBlank()) return
    try {
        val uri = Uri.parse(record.storagePath)
        val mime = try { context.contentResolver.getType(uri) } catch (_: Exception) { null } ?: "*/*"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        try {
            context.startActivity(
                Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}

private fun groupByDate(records: List<TransferRecord>): List<Pair<String, List<TransferRecord>>> {
    if (records.isEmpty()) return emptyList()

    val now = Calendar.getInstance()
    val today = now.get(Calendar.DAY_OF_YEAR)
    val thisYear = now.get(Calendar.YEAR)

    val groups = mutableMapOf<String, MutableList<TransferRecord>>()

    records.forEach { record ->
        val cal = Calendar.getInstance().apply { timeInMillis = record.timestamp }
        val day = cal.get(Calendar.DAY_OF_YEAR)
        val year = cal.get(Calendar.YEAR)

        val header = when {
            year == thisYear && day == today -> "Today"
            year == thisYear && day == today - 1 -> "Yesterday"
            else -> DateFormat.format("MMMM dd, yyyy", Date(record.timestamp)).toString()
        }

        groups.getOrPut(header) { mutableListOf() }.add(record)
    }

    // Keep "Today" first, "Yesterday" second, rest chronologically
    val order = listOf("Today", "Yesterday")
    return groups.entries
        .sortedBy { entry ->
            val idx = order.indexOf(entry.key)
            if (idx >= 0) idx else order.size
        }
        .map { it.key to it.value }
}

private fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val exp = (Math.log(bytes.toDouble()) / Math.log(1024.0)).toInt()
    val pre = "KMGTPE"[exp - 1]
    return String.format("%.1f %sB", bytes / Math.pow(1024.0, exp.toDouble()), pre)
}

private fun formatSpeed(bytesPerSec: Double): String {
    if (bytesPerSec <= 0) return "—"
    val mb = bytesPerSec / (1024.0 * 1024.0)
    return if (mb >= 1) String.format("%.1f MB/s", mb)
    else String.format("%.0f KB/s", bytesPerSec / 1024.0)
}
