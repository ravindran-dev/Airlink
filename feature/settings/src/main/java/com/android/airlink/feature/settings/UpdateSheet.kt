package com.android.airlink.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.android.airlink.designsystem.components.BottomSheet
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.SecondaryButton
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.model.AppUpdate
import com.android.airlink.domain.model.UpdateState
import java.io.File

/** Offers a new version. [canShow] is false on screens that shouldn't be interrupted. */
@Composable
fun UpdateSheet(viewModel: UpdateViewModel, canShow: Boolean) {
    val state by viewModel.state.collectAsState()
    val isVisible by viewModel.isSheetVisible.collectAsState()
    val shown = state.takeIf { isVisible && canShow && it.update != null }

    BottomSheet(value = shown, onDismiss = viewModel::dismiss) { current ->
        val update = current.update ?: return@BottomSheet
        Text(
            if (current is UpdateState.Ready) "Ready to install" else "Update AirLink",
            style = AirLinkTheme.type.headlineSmall,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            "Version ${update.versionName}, ${formatSize(update.sizeBytes)}",
            style = AirLinkTheme.type.bodyLarge,
            color = AirLinkTheme.colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp)
        )
        when (current) {
            is UpdateState.Downloading -> Progress(current.progress)
            is UpdateState.Ready -> Message("AirLink closes while it updates. Your history and settings stay.")
            is UpdateState.Failed -> Message(current.message, isError = true)
            else -> Notes(update)
        }
        Row(Modifier.padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (current is UpdateState.Downloading) {
                SecondaryButton("Cancel", viewModel::dismiss, Modifier.weight(1f))
            } else {
                SecondaryButton("Not now", viewModel::dismiss, Modifier.weight(1f))
                when (current) {
                    is UpdateState.Ready -> InstallButton(current.apkPath, Modifier.weight(1f))
                    is UpdateState.Failed -> PrimaryButton("Try again", viewModel::startDownload, Modifier.weight(1f))
                    else -> PrimaryButton("Download", viewModel::startDownload, Modifier.weight(1f))
                }
            }
        }
    }
}

private val UpdateState.update: AppUpdate?
    get() = when (this) {
        is UpdateState.Available -> update
        is UpdateState.Downloading -> update
        is UpdateState.Ready -> update
        is UpdateState.Failed -> update
        else -> null
    }

@Composable
private fun Notes(update: AppUpdate) {
    if (update.notes.isEmpty()) return
    Text(
        update.notes.lines().joinToString("\n") { it.replace(Regex("^\\s*[-*] "), "•  ") },
        style = AirLinkTheme.type.bodyLarge,
        modifier = Modifier.padding(top = 20.dp).heightIn(max = 280.dp).verticalScroll(rememberScrollState())
    )
}

@Composable
private fun Message(text: String, isError: Boolean = false) {
    Text(
        text,
        style = AirLinkTheme.type.bodyLarge,
        color = if (isError) AirLinkTheme.colors.error else AirLinkTheme.colors.text,
        modifier = Modifier.padding(top = 20.dp)
    )
}

@Composable
private fun Progress(progress: Float) {
    val colors = AirLinkTheme.colors
    Text(
        "Downloading, ${(progress * 100).toInt()}%",
        style = AirLinkTheme.type.bodyLarge,
        modifier = Modifier.padding(top = 20.dp, bottom = 12.dp)
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(CircleShape)
            .background(colors.linkTrack)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f) }
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress).clip(CircleShape).background(colors.primaryBrush))
    }
}

@Composable
private fun InstallButton(apkPath: String, modifier: Modifier) {
    val context = LocalContext.current
    // Android asks once whether AirLink may install apps, in system settings.
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) openInstaller(context, apkPath)
    }
    PrimaryButton("Install", {
        if (context.packageManager.canRequestPackageInstalls()) {
            openInstaller(context, apkPath)
        } else {
            val packageUri = Uri.fromParts("package", context.packageName, null)
            try {
                settings.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri))
            } catch (e: ActivityNotFoundException) {
                // No such settings screen here. The installer asks by itself.
                openInstaller(context, apkPath)
            }
        }
    }, modifier)
}

private fun openInstaller(context: Context, apkPath: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", File(apkPath))
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    )
}
