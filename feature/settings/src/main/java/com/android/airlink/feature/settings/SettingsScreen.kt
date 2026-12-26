package com.android.airlink.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.components.BottomSheet
import com.android.airlink.designsystem.components.InfoRow
import com.android.airlink.designsystem.components.NameField
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.RadioRow
import com.android.airlink.designsystem.components.ScreenHeader
import com.android.airlink.designsystem.components.SecondaryButton
import com.android.airlink.designsystem.components.SectionLabel
import com.android.airlink.designsystem.components.SegmentedControl
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.model.ThemeMode
import com.android.airlink.domain.model.UpdateState
import com.android.airlink.domain.model.VisibilityMode

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, updateViewModel: UpdateViewModel, onNavigateBack: () -> Unit) {
    val name by viewModel.deviceName.collectAsState()
    val visibility by viewModel.visibilityMode.collectAsState()
    val theme by viewModel.themeMode.collectAsState()
    val update by updateViewModel.state.collectAsState()
    val colors = AirLinkTheme.colors
    val context = LocalContext.current
    val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    // The text being edited, or null while the sheet is closed.
    var draft by rememberSaveable { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        ScreenHeader("Settings", Modifier.padding(top = 4.dp), onBack = onNavigateBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 24.dp)) {
            SectionLabel("Phone name", Modifier.padding(horizontal = 24.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "Change name") { draft = name.orEmpty() }
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    name.orEmpty(),
                    style = AirLinkTheme.type.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(AirLinkIcons.Edit, contentDescription = null, tint = colors.text, modifier = Modifier.size(24.dp))
            }

            SectionLabel("Who can find this phone", Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp))
            Column(Modifier.selectableGroup()) {
                RadioRow(
                    "Everyone nearby", "Any phone with AirLink open can see yours", visibility == VisibilityMode.EVERYONE
                ) { viewModel.updateVisibilityMode(VisibilityMode.EVERYONE) }
                RadioRow(
                    "Hidden", "No one can see you, but you can still send", visibility == VisibilityMode.HIDDEN
                ) { viewModel.updateVisibilityMode(VisibilityMode.HIDDEN) }
            }

            SectionLabel("Theme", Modifier.padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 10.dp))
            SegmentedControl(
                listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"),
                theme,
                viewModel::updateThemeMode,
                Modifier.padding(horizontal = 24.dp)
            )

            SectionLabel("About", Modifier.padding(start = 24.dp, end = 24.dp, top = 32.dp))
            InfoRow(
                AirLinkIcons.Lock,
                "Always encrypted",
                "Only the two phones can read the files you send",
                Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
            )
            InfoRow(AirLinkIcons.Info, "Version", null, Modifier.padding(horizontal = 24.dp)) {
                Text(version, style = AirLinkTheme.type.bodyLarge, color = colors.textSecondary)
            }
            InfoRow(
                AirLinkIcons.Refresh,
                "Updates",
                describe(update),
                Modifier
                    .clickable(role = Role.Button, onClick = updateViewModel::checkOrOpen)
                    .padding(horizontal = 24.dp)
            ) {
                Icon(AirLinkIcons.ChevronRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
            }
        }
    }

    BottomSheet(value = draft, onDismiss = { draft = null }) { text ->
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { focus.requestFocus() }
        fun save() {
            viewModel.updateDeviceName(text)
            draft = null
        }
        Text("Phone name", style = AirLinkTheme.type.headlineSmall, modifier = Modifier.semantics { heading() })
        Text(
            "People nearby see this name.",
            style = AirLinkTheme.type.bodyLarge,
            color = colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp, bottom = 20.dp)
        )
        NameField(text, { draft = it }, { if (text.isNotBlank()) save() }, Modifier.focusRequester(focus))
        Row(Modifier.padding(top = 32.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SecondaryButton("Cancel", { draft = null }, Modifier.weight(1f))
            PrimaryButton("Save", ::save, Modifier.weight(1f), enabled = text.isNotBlank())
        }
    }
}

private fun describe(state: UpdateState) = when (state) {
    UpdateState.Unknown -> "Check for a new version"
    UpdateState.Checking -> "Checking"
    UpdateState.UpToDate -> "You have the latest version"
    UpdateState.CheckFailed -> "Couldn’t check. Connect to the internet, then tap to try again"
    is UpdateState.Available -> "Version ${state.update.versionName} is available"
    is UpdateState.Downloading -> "Downloading, ${(state.progress * 100).toInt()}%"
    is UpdateState.Ready -> "Version ${state.update.versionName} is ready to install"
    is UpdateState.Failed -> "The update didn’t download. Tap to try again"
}
