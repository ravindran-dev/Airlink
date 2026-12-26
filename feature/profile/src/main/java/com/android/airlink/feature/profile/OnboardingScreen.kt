package com.android.airlink.feature.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.android.airlink.core.permissions.PermissionManager
import com.android.airlink.designsystem.components.IconAction
import com.android.airlink.designsystem.components.InfoRow
import com.android.airlink.designsystem.components.NameField
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.SectionLabel
import com.android.airlink.designsystem.components.SentMark
import com.android.airlink.designsystem.components.SmallButton
import com.android.airlink.designsystem.components.TextAction
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.findActivity

private enum class Access(val title: String, val purpose: String, val icon: ImageVector, val permissions: List<String>) {
    NEARBY("Nearby devices", "Finds phones over Bluetooth", AirLinkIcons.Bluetooth, PermissionManager.bluetoothPermissions),
    WIFI("Wi-Fi and location", "Links the two phones directly", AirLinkIcons.Wifi, PermissionManager.wifiPermissions),
    // Android 9 and older can't save received files without it.
    STORAGE(
        "Storage",
        if (PermissionManager.storagePermissions.isEmpty()) "Browse pictures, videos and music" else "Saves the files you receive",
        AirLinkIcons.Folder,
        PermissionManager.storagePermissions.ifEmpty { PermissionManager.mediaPermissions }
    ),
    CAMERA("Camera", "Scans a QR code to pair", AirLinkIcons.Camera, PermissionManager.cameraPermissions),
    NOTIFICATIONS("Notifications", "Tells you when files arrive", AirLinkIcons.Notifications, PermissionManager.notificationPermissions);

    val isNeeded: Boolean get() = this == NEARBY || this == WIFI || (this == STORAGE && PermissionManager.storagePermissions.isNotEmpty())

    fun isGranted(context: Context) =
        if (this == STORAGE && !isNeeded) PermissionManager.canBrowseMedia(context)
        else PermissionManager.arePermissionsGranted(context, permissions)
}

@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel, logo: Painter, onOnboardingCompleted: () -> Unit) {
    val name by viewModel.deviceName.collectAsState()
    var step by rememberSaveable { mutableStateOf(0) }
    BackHandler(enabled = step == 1) { step = 0 }

    Column(Modifier.fillMaxSize().background(AirLinkTheme.colors.background).safeDrawingPadding()) {
        if (step == 0) {
            NameStep(name, viewModel::updateDeviceName, logo) { step = 1 }
        } else {
            AccessStep(onBack = { step = 0 }) { viewModel.finishOnboarding(onOnboardingCompleted) }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.NameStep(
    name: String,
    onNameChange: (String) -> Unit,
    logo: Painter,
    onNext: () -> Unit
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(top = 48.dp, bottom = 24.dp)) {
        Image(logo, contentDescription = "AirLink", modifier = Modifier.size(88.dp).clip(RoundedCornerShape(23.dp)))
        Text(
            "Name this phone",
            style = AirLinkTheme.type.headlineLarge,
            modifier = Modifier.padding(top = 40.dp).semantics { heading() }
        )
        Text(
            "People nearby see this name when you send them something.",
            style = AirLinkTheme.type.bodyLarge,
            color = AirLinkTheme.colors.textSecondary,
            modifier = Modifier.padding(top = 10.dp, bottom = 40.dp)
        )
        NameField(name, onNameChange, onDone = { if (name.isNotBlank()) onNext() })
    }
    PrimaryButton("Next", onNext, Modifier.padding(horizontal = 24.dp, vertical = 24.dp), enabled = name.isNotBlank())
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.AccessStep(onBack: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val colors = AirLinkTheme.colors
    var granted by remember { mutableStateOf(Access.entries.filter { it.isGranted(context) }.toSet()) }
    var blocked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var requested by rememberSaveable { mutableStateOf<String?>(null) }

    // Check on every return to the screen: permissions can be changed in system settings.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = Access.entries.filter { it.isGranted(context) }.toSet()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = Access.entries.filter { it.isGranted(context) }.toSet()
        val access = requested?.let(Access::valueOf)
        val activity = context.findActivity()
        if (access != null && access !in granted && activity != null) {
            // After two refusals Android stops showing the dialog, so asking again would do nothing.
            val isBlocked = PermissionManager.getMissingPermissions(context, access.permissions)
                .none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
            if (isBlocked) blocked = blocked + access.name
        }
    }

    val rows: @Composable (List<Access>) -> Unit = { items ->
        items.forEach { access ->
            AccessRow(
                access,
                isGranted = access in granted,
                isBlocked = access.name in blocked,
                onAllow = {
                    requested = access.name
                    launcher.launch(access.permissions.toTypedArray())
                },
                onOpenSettings = { openAppSettings(context) }
            )
        }
    }
    // Nothing to ask for on this Android version, such as notifications before Android 13.
    val asked = Access.entries.filter { it.permissions.isNotEmpty() }
    val (needed, optional) = asked.partition { it.isNeeded }
    val missing = needed.filter { it !in granted }

    IconAction(AirLinkIcons.ArrowBack, "Back", onBack, Modifier.padding(start = 8.dp, top = 4.dp))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Text("Allow access", style = AirLinkTheme.type.headlineLarge, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
        Text(
            "AirLink works phone to phone, so Android asks for these.",
            style = AirLinkTheme.type.bodyLarge,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp)
        )
        SectionLabel("Needed to send and receive")
        rows(needed)
        SectionLabel("Optional, you can do these later", Modifier.padding(top = 20.dp))
        rows(optional)
    }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (missing.isNotEmpty()) {
            Text(
                "Still needed: ${missing.joinToString(" and ") { it.title }}.",
                style = AirLinkTheme.type.bodyMedium,
                color = colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
        PrimaryButton("Start using AirLink", onFinish, enabled = missing.isEmpty())
    }
}

@Composable
private fun AccessRow(
    access: Access,
    isGranted: Boolean,
    isBlocked: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = AirLinkTheme.colors
    val showBlocked = isBlocked && !isGranted
    InfoRow(
        access.icon,
        access.title,
        access.purpose,
        Modifier.heightIn(min = 76.dp),
        iconTint = colors.text,
        subtitleContent = if (!showBlocked) null else ({
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(AirLinkIcons.Blocked, contentDescription = null, tint = colors.error, modifier = Modifier.size(16.dp))
                Text("Blocked in system settings", style = AirLinkTheme.type.bodyMedium, color = colors.error)
            }
        })
    ) {
        when {
            isGranted -> SentMark("Allowed")
            showBlocked -> TextAction("Settings", onOpenSettings, trailingIcon = AirLinkIcons.OpenExternal)
            else -> SmallButton("Allow", onAllow)
        }
    }
}

private fun openAppSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}
