package com.android.airlink.feature.qr

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.ScreenHeader
import com.android.airlink.designsystem.components.SegmentedControl
import com.android.airlink.designsystem.components.TextAction
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.model.Device
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.BarcodeView
import kotlinx.coroutines.delay
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

private val CameraBackground = Color(0xFF10131C)
private val QrColor = Color(0xFF07123A)
private const val PROBLEM_SHOWN_MS = 4_000L

/** Why a scanned code can't be used. */
private enum class ScanProblem(val title: String, val body: String) {
    NOT_AIRLINK("That isn’t an AirLink code", "On the other phone, open Send, then the QR button."),
    OWN_CODE("That’s this phone’s own code", "Scan the code on the other phone.")
}

@Composable
fun QrPairingScreen(viewModel: QrViewModel, onDeviceScanned: (Device) -> Unit, onNavigateBack: () -> Unit) {
    val localDevice by viewModel.localDevice.collectAsState()
    var scanning by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current

    fun cameraGranted() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    var hasCamera by remember { mutableStateOf(cameraGranted()) }
    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCamera = it }
    // Picks up a permission granted in system settings.
    OnLifecycle(onResume = { hasCamera = cameraGranted() })

    val colors = AirLinkTheme.colors
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        ScreenHeader("QR code", Modifier.padding(top = 4.dp), onBack = onNavigateBack)
        SegmentedControl(
            listOf(false to "My code", true to "Scan"),
            scanning,
            { scan ->
                scanning = scan
                if (scan && !hasCamera) cameraLauncher.launch(Manifest.permission.CAMERA)
            },
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
        )
        when {
            !scanning -> MyCode(localDevice)
            hasCamera -> Scan(localDevice?.id, onDeviceScanned)
            else -> CameraBlocked(onShowCode = { scanning = false }, onOpenSettings = { openAppSettings(context) })
        }
    }
}

@Composable
private fun MyCode(device: Device?) {
    if (device == null) return
    val matrix = remember(device) {
        val content = JSONObject()
            .put("id", device.id)
            .put("name", device.name)
            .put("model", device.model)
            .put("pk", device.publicKeyBase64)
            .toString()
        // One cell per module; the tile around it is the quiet zone.
        QRCodeWriter().encode(
            content, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8")
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // White in both themes, because many scanners can't read a light code on a dark background.
        QrTile(matrix, "QR code for ${device.name}", Modifier.widthIn(max = 328.dp).fillMaxWidth().aspectRatio(1f))
        Text(
            device.name,
            style = AirLinkTheme.type.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 28.dp)
        )
        Text(
            "Ask the other person to scan this in AirLink.",
            style = AirLinkTheme.type.bodyLarge,
            color = AirLinkTheme.colors.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun QrTile(matrix: BitMatrix, description: String, modifier: Modifier) {
    Canvas(
        modifier
            .background(Color.White, RoundedCornerShape(32.dp))
            .padding(32.dp)
            .semantics { contentDescription = description }
    ) {
        val cell = size.width / matrix.width
        for (y in 0 until matrix.height) {
            var x = 0
            while (x < matrix.width) {
                if (!matrix[x, y]) {
                    x++
                    continue
                }
                val start = x
                while (x < matrix.width && matrix[x, y]) x++
                // Slightly too large, so that no hairlines show between the cells.
                drawRect(QrColor, Offset(start * cell, y * cell), Size((x - start) * cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

@Composable
private fun CameraBlocked(onShowCode: () -> Unit, onOpenSettings: () -> Unit) {
    val colors = AirLinkTheme.colors
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 72.dp, bottom = 24.dp)
    ) {
        Icon(AirLinkIcons.Camera, contentDescription = null, tint = colors.text, modifier = Modifier.size(40.dp))
        Text(
            "The camera is blocked",
            style = AirLinkTheme.type.headlineSmall,
            modifier = Modifier.padding(top = 20.dp).semantics { heading() }
        )
        Text(
            "To scan a code, open system settings and allow the camera for AirLink.",
            style = AirLinkTheme.type.bodyLarge,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = 6.dp, bottom = 24.dp)
        )
        PrimaryButton("Open system settings", onOpenSettings, icon = AirLinkIcons.OpenExternal)
        TextAction("Show my code instead", onShowCode, Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun Scan(ownDeviceId: String?, onDeviceScanned: (Device) -> Unit) {
    var problem by remember { mutableStateOf<ScanProblem?>(null) }
    // Counts repeats, so that the message stays while the camera is still on the wrong code.
    var sightings by remember { mutableStateOf(0) }
    LaunchedEffect(sightings) {
        delay(PROBLEM_SHOWN_MS)
        problem = null
    }
    val colors = AirLinkTheme.colors
    Box(Modifier.fillMaxSize().background(CameraBackground)) {
        QrScanner(ownDeviceId, onDeviceScanned) {
            problem = it
            sightings++
        }
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 72.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp)
        ) {
            ScanFrame(if (problem == null) Color.White else Color(0xFFFF9A8A))
            Text(
                "Point at the code on the other phone",
                style = AirLinkTheme.type.labelLarge,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(CameraBackground.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
        problem?.let { shown ->
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(24.dp)
                    .fillMaxWidth()
                    .background(colors.surface, RoundedCornerShape(24.dp))
                    .padding(20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(AirLinkIcons.Error, contentDescription = null, tint = colors.error, modifier = Modifier.size(24.dp))
                Column {
                    Text(shown.title, style = AirLinkTheme.type.titleSmall)
                    Text(shown.body, style = AirLinkTheme.type.bodyMedium, color = colors.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ScanFrame(color: Color) {
    Canvas(Modifier.size(260.dp)) {
        val inset = 4.dp.toPx()
        val arc = 64.dp.toPx()
        val arm = 74.dp.toPx()
        val end = size.width - inset
        val path = Path().apply {
            moveTo(inset, arm)
            arcTo(Rect(inset, inset, inset + arc, inset + arc), 180f, 90f, false)
            lineTo(arm, inset)
            moveTo(size.width - arm, inset)
            arcTo(Rect(end - arc, inset, end, inset + arc), 270f, 90f, false)
            lineTo(end, arm)
            moveTo(end, size.height - arm)
            arcTo(Rect(end - arc, end - arc, end, end), 0f, 90f, false)
            lineTo(size.width - arm, end)
            moveTo(arm, end)
            arcTo(Rect(inset, end - arc, inset + arc, end), 90f, 90f, false)
            lineTo(inset, size.height - arm)
        }
        drawPath(path, color, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun QrScanner(ownDeviceId: String?, onDeviceScanned: (Device) -> Unit, onProblem: (ScanProblem) -> Unit) {
    val context = LocalContext.current
    val currentOwnId by rememberUpdatedState(ownDeviceId)
    val currentOnScanned by rememberUpdatedState(onDeviceScanned)
    val currentOnProblem by rememberUpdatedState(onProblem)
    // The scanner can report the same code several times before it pauses.
    val handled = remember { AtomicBoolean(false) }
    val scanner = remember {
        BarcodeView(context).apply {
            decodeContinuous { result ->
                val device = parseDevice(result.text)
                when {
                    device == null -> currentOnProblem(ScanProblem.NOT_AIRLINK)
                    device.id == currentOwnId -> currentOnProblem(ScanProblem.OWN_CODE)
                    handled.compareAndSet(false, true) -> {
                        pause()
                        currentOnScanned(device)
                    }
                }
            }
        }
    }
    OnLifecycle(
        // Runs again after the file picker closes, so a second scan works.
        onResume = {
            handled.set(false)
            scanner.resume()
        },
        // Also runs when the tab or screen closes, which releases the camera.
        onPause = { scanner.pause() }
    )
    AndroidView(factory = { scanner }, modifier = Modifier.fillMaxSize())
}

/** Runs [onResume] when the screen is resumed (or already is) and [onPause] when it pauses or leaves. */
@Composable
private fun OnLifecycle(onResume: () -> Unit, onPause: () -> Unit = {}) {
    val owner = LocalLifecycleOwner.current
    val currentOnResume by rememberUpdatedState(onResume)
    val currentOnPause by rememberUpdatedState(onPause)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> currentOnResume()
                Lifecycle.Event.ON_PAUSE -> currentOnPause()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            currentOnPause()
        }
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}

/** Returns null if [text] isn't an AirLink code. */
private fun parseDevice(text: String?): Device? = try {
    val json = JSONObject(text.orEmpty())
    Device(
        id = json.getString("id"),
        name = json.getString("name"),
        model = json.getString("model"),
        publicKeyBase64 = json.getString("pk"),
        capabilities = "P2P,ENC,WIFI_DIRECT,LAN",
        appVersion = 1
    )
} catch (_: JSONException) {
    null
}

