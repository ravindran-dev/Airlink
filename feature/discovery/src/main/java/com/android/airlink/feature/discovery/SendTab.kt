package com.android.airlink.feature.discovery

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.android.airlink.designsystem.components.IconAction
import com.android.airlink.designsystem.components.LocalTabBarSpace
import com.android.airlink.designsystem.components.RADAR_TURN_MS
import com.android.airlink.designsystem.components.Radar
import com.android.airlink.designsystem.components.RadarPhone
import com.android.airlink.designsystem.components.SecondaryButton
import com.android.airlink.designsystem.components.SendControl
import com.android.airlink.designsystem.components.TonalButton
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkColors
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion
import com.android.airlink.domain.model.Device
import com.android.airlink.domain.model.Proximity
import kotlinx.coroutines.delay

private const val SCAN_MS = RADAR_TURN_MS * 2L
// Reading a phone's name over Bluetooth can take a while, so an empty scan runs longer.
private const val EMPTY_SCAN_MS = RADAR_TURN_MS * 5L
private const val MAX_RADAR_PHONES = 5

private enum class SendMode { BLUETOOTH_OFF, WIFI_OFF, RADAR, NOBODY, LIST }

/** How far the current scan has come. Ordered, because a scan only moves forward. */
private object ScanStage {
    const val SCANNING = 0
    const val SCANNED = 1
    const val GAVE_UP = 2
}

@Composable
fun SendTab(
    viewModel: DiscoveryViewModel,
    onPhoneSelected: (Device) -> Unit,
    onPickFiles: () -> Unit,
    onOpenQr: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val phones by viewModel.nearbyPhones.collectAsState()
    val localDevice by viewModel.localDevice.collectAsState()
    val isBluetoothOn by viewModel.isBluetoothOn.collectAsState()
    val isWifiOn by viewModel.isWifiOn.collectAsState()
    val isVisible by viewModel.isVisible.collectAsState()
    val context = LocalContext.current

    var scan by rememberSaveable { mutableIntStateOf(0) }
    var stage by rememberSaveable { mutableIntStateOf(ScanStage.SCANNING) }
    val isReady = isBluetoothOn && isWifiOn
    LaunchedEffect(isReady, scan) {
        if (!isReady) return@LaunchedEffect
        viewModel.startDiscovery()
        if (stage < ScanStage.SCANNED) {
            delay(SCAN_MS)
            stage = ScanStage.SCANNED
        }
        if (stage < ScanStage.GAVE_UP) {
            delay(EMPTY_SCAN_MS - SCAN_MS)
            stage = ScanStage.GAVE_UP
        }
    }
    fun scanAgain() {
        viewModel.refreshDiscovery()
        stage = ScanStage.SCANNING
        scan++
    }

    val isLargeText = LocalDensity.current.fontScale >= 1.5f
    val mode = when {
        !isBluetoothOn -> SendMode.BLUETOOTH_OFF
        !isWifiOn -> SendMode.WIFI_OFF
        phones.isEmpty() && stage == ScanStage.GAVE_UP -> SendMode.NOBODY
        isLargeText || phones.size > MAX_RADAR_PHONES -> SendMode.LIST
        stage == ScanStage.SCANNING || phones.isEmpty() -> SendMode.RADAR
        else -> SendMode.LIST
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    localDevice?.name.orEmpty(),
                    style = AirLinkTheme.type.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (isVisible) "Visible to everyone nearby" else "Hidden, but you can still send",
                    style = AirLinkTheme.type.bodyMedium,
                    color = AirLinkTheme.colors.textSecondary
                )
            }
            IconAction(AirLinkIcons.QrCode, "QR code", onOpenQr)
            IconAction(AirLinkIcons.Settings, "Settings", onOpenSettings)
        }

        Crossfade(mode, Modifier.weight(1f), tween(150), label = "mode") { shown ->
            when (shown) {
                SendMode.BLUETOOTH_OFF -> Problem(
                    AirLinkIcons.BluetoothOff, "Bluetooth is off", "AirLink uses Bluetooth to find phones near you."
                )
                SendMode.WIFI_OFF -> Problem(
                    AirLinkIcons.WifiOff,
                    "Wi-Fi is off",
                    "Files travel between the phones over Wi-Fi. You don’t need to join a network or have internet."
                )
                SendMode.NOBODY -> Nobody(onSearchAgain = ::scanAgain, onScanCode = onOpenQr)
                SendMode.RADAR -> Column(Modifier.fillMaxSize()) {
                    if (phones.isEmpty()) {
                        Title("Looking for phones", "Open AirLink on the other phone too")
                    } else {
                        Title(
                            if (phones.size == 1) "1 phone so far" else "${phones.size} phones so far",
                            "Tap one, or start with the files"
                        )
                    }
                    Radar(
                        phones = phones.take(MAX_RADAR_PHONES).map { phone ->
                            RadarPhone(
                                phone.device.id, phone.device.name, describe(phone), iconFor(phone.device), phone.proximity.ordinal
                            )
                        },
                        onPhoneClick = { id -> phones.firstOrNull { it.device.id == id }?.let { onPhoneSelected(it.device) } },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
                SendMode.LIST -> Column(Modifier.fillMaxSize()) {
                    Title(
                        when (phones.size) {
                            0 -> "Looking for phones"
                            1 -> "1 phone nearby"
                            else -> "${phones.size} phones nearby"
                        },
                        if (phones.isEmpty()) "Open AirLink on the other phone too" else "Tap a phone to send to it",
                        onScanAgain = ::scanAgain
                    )
                    PhoneLine(phones, onPhoneSelected, Modifier.weight(1f).padding(top = 12.dp))
                }
            }
        }

        val control = Modifier.padding(horizontal = 20.dp)
        when (mode) {
            SendMode.BLUETOOTH_OFF -> SendControl(
                "Turn on Bluetooth", "Then you can send files", { turnOnBluetooth(context) }, control, AirLinkIcons.Bluetooth
            )
            SendMode.WIFI_OFF -> SendControl(
                "Turn on Wi-Fi", "Then you can send files", { openWifiSettings(context) }, control, AirLinkIcons.Wifi
            )
            else -> SendControl("Send files", "Pick files, then touch any phone", onPickFiles, control)
        }
        Spacer(Modifier.height(14.dp + LocalTabBarSpace.current))
    }
}

@Composable
private fun Title(title: String, subtitle: String, onScanAgain: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 24.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                title,
                style = AirLinkTheme.type.headlineLarge,
                modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }
            )
            Text(subtitle, style = AirLinkTheme.type.bodyLarge, color = AirLinkTheme.colors.textSecondary)
        }
        if (onScanAgain != null) IconAction(AirLinkIcons.Radar, "Scan again", onScanAgain)
    }
}

/** A broken-off link above the Send button, for when there is nobody to send to. */
@Composable
private fun BoxScope.BrokenLink() {
    val colors = AirLinkTheme.colors
    Canvas(Modifier.align(Alignment.BottomStart).width(104.dp).height(154.dp)) {
        val x = 52.dp.toPx()
        drawLine(
            colors.outline, Offset(x, size.height + 20.dp.toPx()), Offset(x, size.height - 50.dp.toPx()),
            16.dp.toPx(), StrokeCap.Round
        )
        repeat(5) { drawCircle(colors.linkTrack, 4.dp.toPx(), Offset(x, size.height - (78 + 18 * it).dp.toPx())) }
    }
}

@Composable
private fun Problem(icon: ImageVector, title: String, body: String) {
    Box(Modifier.fillMaxSize()) {
        BrokenLink()
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = AirLinkTheme.colors.text, modifier = Modifier.size(40.dp))
            Text(title, style = AirLinkTheme.type.headlineLarge, modifier = Modifier.padding(top = 12.dp).semantics { heading() })
            Text(body, style = AirLinkTheme.type.bodyLarge, color = AirLinkTheme.colors.textSecondary)
        }
    }
}

@Composable
private fun Nobody(onSearchAgain: () -> Unit, onScanCode: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        BrokenLink()
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            Title("No phones found", "Check these on the other phone:")
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Hint(AirLinkIcons.Phone, "Open AirLink on the other phone")
                Hint(AirLinkIcons.Visibility, "Set it to Everyone nearby in Settings")
                Hint(AirLinkIcons.Bluetooth, "Turn on Bluetooth and Wi-Fi on both")
                Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TonalButton("Search again", onSearchAgain, Modifier.weight(1f), AirLinkIcons.Refresh)
                    SecondaryButton("Scan code", onScanCode, Modifier.weight(1f), AirLinkIcons.Scan)
                }
            }
        }
    }
}

@Composable
private fun Hint(icon: ImageVector, text: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = AirLinkTheme.colors.textSecondary, modifier = Modifier.size(24.dp))
        Text(text, style = AirLinkTheme.type.bodyLarge)
    }
}

private val firstPhoneGap = 23.dp

/** The phones along a line that grows out of the Send button, closest at the bottom. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneLine(phones: List<NearbyPhone>, onSelect: (Device) -> Unit, modifier: Modifier) {
    val rowHeight = if (phones.size > 4) 73.dp else 98.dp
    val colors = AirLinkTheme.colors
    LazyColumn(
        modifier = modifier.fillMaxWidth().clipToBounds(),
        reverseLayout = true,
        contentPadding = PaddingValues(top = 8.dp)
    ) {
        itemsIndexed(phones, key = { _, phone -> phone.device.id }) { index, phone ->
            val x = lineX(phone.proximity)
            val previousX = phones.getOrNull(index - 1)?.let { lineX(it.proximity) } ?: lineX(Proximity.VERY_CLOSE)
            val gap = if (index == 0) firstPhoneGap else 0.dp
            val isLit = phone.proximity == Proximity.VERY_CLOSE
            Box(
                Modifier
                    // Each row draws the line down to the row below, so it has to stay behind that one.
                    .zIndex(-index.toFloat())
                    .animateItem(tween(520, easing = Motion.Emphasized))
                    .fillMaxWidth()
                    .drawBehind {
                        val center = (rowHeight / 2).toPx()
                        val below = if (index == 0) size.height + 20.dp.toPx() else center + rowHeight.toPx()
                        val paint = if (isLit) {
                            litBrush(colors, 72.dp + rowHeight * (index - 1), 72.dp + rowHeight * index, below, center, index == 0)
                        } else {
                            Brush.verticalGradient(listOf(colors.linkTrack, colors.linkTrack))
                        }
                        drawPath(
                            linePath(previousX.toPx(), below, x.toPx(), center, if (index == 0) firstPhoneGap.toPx() else 0f),
                            paint,
                            style = Stroke(12.dp.toPx())
                        )
                    }
                    .clickable(role = Role.Button, onClickLabel = "Send to ${phone.device.name}") { onSelect(phone.device) }
                    .padding(bottom = gap)
                    .height(rowHeight)
            ) {
                PhoneOnLine(phone, x, isLit)
            }
        }
        item(key = "looking") {
            val x = phones.lastOrNull()?.let { lineX(it.proximity) } ?: lineX(Proximity.VERY_CLOSE)
            LookingTail(x, if (phones.isEmpty()) 0.dp else rowHeight / 2, Modifier.zIndex(-1000f).animateItem())
        }
    }
}

private fun lineX(proximity: Proximity): Dp = (52 + 32 * proximity.ordinal).dp

/** Colours the part of the line between two heights above the Send button. */
private fun litBrush(colors: AirLinkColors, from: Dp, to: Dp, startY: Float, endY: Float, isFirst: Boolean): Brush {
    fun at(height: Dp) = lerp(colors.linkStart, colors.linkMid, (height / 160.dp).coerceIn(0f, 1f))
    return Brush.verticalGradient(listOf(at(if (isFirst) 0.dp else from), at(to)), startY = startY, endY = endY)
}

/** From the phone below at ([fromX], [fromY]) up to ([toX], [toY]), with a bend if they aren't aligned. */
private fun linePath(fromX: Float, fromY: Float, toX: Float, toY: Float, extra: Float) = Path().apply {
    moveTo(fromX, fromY)
    if (fromX != toX) {
        val bendStart = toY + (fromY - toY - extra) * 0.75f
        val bendEnd = toY + (fromY - toY - extra) * 0.25f
        val height = bendStart - bendEnd
        lineTo(fromX, bendStart)
        cubicTo(fromX, bendStart - height * 0.6f, toX, bendEnd + height * 0.6f, toX, bendEnd)
    }
    lineTo(toX, toY)
}

@Composable
private fun PhoneOnLine(phone: NearbyPhone, x: Dp, isLit: Boolean) {
    val colors = AirLinkTheme.colors
    Row(
        Modifier.fillMaxSize().padding(start = x - 24.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(48.dp)
                .background(colors.surface, CircleShape)
                .border(3.dp, if (isLit) colors.linkMid else colors.linkTrack, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(iconFor(phone.device), contentDescription = null, tint = colors.text, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(phone.device.name, style = AirLinkTheme.type.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                describe(phone),
                style = AirLinkTheme.type.bodyMedium,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** The loose end of the line. */
@Composable
private fun LookingTail(x: Dp, below: Dp, modifier: Modifier) {
    val track: Color = AirLinkTheme.colors.linkTrack
    Box(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .drawBehind {
                val left = x.toPx()
                val bend = 22.dp.toPx()
                val top = 10.dp.toPx()
                val path = Path().apply {
                    moveTo(left, size.height + below.toPx() + 20.dp.toPx())
                    lineTo(left, top + bend)
                    arcTo(Rect(left, top, left + 2 * bend, top + 2 * bend), 180f, 180f, false)
                    lineTo(left + 2 * bend, top + bend + 6.dp.toPx())
                }
                drawPath(path, track, style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
                drawCircle(track, 11.dp.toPx(), Offset(left + 2 * bend, top + bend + 8.dp.toPx()))
            }
    ) {
        Text(
            "Still looking",
            style = AirLinkTheme.type.bodyMedium,
            color = AirLinkTheme.colors.textSecondary,
            modifier = Modifier.offset(x + 68.dp, 28.dp)
        )
    }
}

private fun describe(phone: NearbyPhone): String {
    val distance = when (phone.proximity) {
        Proximity.VERY_CLOSE -> "very close"
        Proximity.NEARBY -> "nearby"
        Proximity.FURTHER_AWAY -> "further away"
    }
    val model = phone.device.model
    return if (model.isBlank() || model == phone.device.name) distance.replaceFirstChar { it.uppercase() } else "$model, $distance"
}

private fun iconFor(device: Device): ImageVector {
    val text = "${device.name} ${device.model}"
    val isTablet = listOf("tab", "pad", "tablet").any { Regex("\\b$it\\b", RegexOption.IGNORE_CASE).containsMatchIn(text) }
    return if (isTablet) AirLinkIcons.Tablet else AirLinkIcons.Phone
}

private fun turnOnBluetooth(context: Context) = start(
    context, Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
)

private fun openWifiSettings(context: Context) {
    val settings = Intent(Settings.ACTION_WIFI_SETTINGS)
    // The panel slides over the app, so people don't lose their place.
    val first = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_WIFI) else settings
    start(context, first, settings)
}

private fun start(context: Context, first: Intent, fallback: Intent) {
    try {
        context.startActivity(first)
    } catch (_: ActivityNotFoundException) {
        context.startActivity(fallback)
    } catch (_: SecurityException) {
        // The Bluetooth permission was taken away.
        context.startActivity(fallback)
    }
}
