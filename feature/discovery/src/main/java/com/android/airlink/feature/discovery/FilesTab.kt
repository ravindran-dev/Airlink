package com.android.airlink.feature.discovery

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.android.airlink.core.permissions.PermissionManager
import com.android.airlink.designsystem.components.EmptyState
import com.android.airlink.designsystem.components.FileRow
import com.android.airlink.designsystem.components.IconAction
import com.android.airlink.designsystem.components.InfoRow
import com.android.airlink.designsystem.components.LocalTabBarSpace
import com.android.airlink.designsystem.components.PrimaryButton
import com.android.airlink.designsystem.components.ScreenHeader
import com.android.airlink.designsystem.components.SelectionMark
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.domain.format.formatFileCount
import com.android.airlink.domain.format.formatSize
import com.android.airlink.domain.model.appPackageOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class PickerCategory(val name: String, val icon: ImageVector, val mimeTypes: List<String>)

/** Android doesn't let apps list these, so they open its file picker. */
private val pickerCategories = listOf(
    PickerCategory(
        "Documents", AirLinkIcons.Document,
        listOf(
            "application/pdf", "text/*", "application/rtf", "application/msword",
            "application/vnd.ms-excel", "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.oasis.opendocument.presentation"
        )
    ),
    PickerCategory("App files", AirLinkIcons.Android, listOf("application/vnd.android.package-archive")),
    PickerCategory(
        "Archives", AirLinkIcons.Archive,
        listOf(
            "application/zip", "application/x-zip-compressed", "application/x-tar", "application/gzip",
            "application/x-7z-compressed", "application/vnd.rar", "application/x-rar-compressed"
        )
    )
)

private fun iconFor(folder: Folder): ImageVector = when (folder) {
    Folder.RECEIVED -> AirLinkIcons.Download
    Folder.APPS -> AirLinkIcons.Android
    Folder.IMAGES -> AirLinkIcons.Image
    Folder.VIDEOS -> AirLinkIcons.Video
    Folder.MUSIC -> AirLinkIcons.Music
}

@Composable
fun FilesTab(
    viewModel: FilesViewModel,
    onSend: (uris: List<String>) -> Unit,
    onPickFiles: (mimeTypes: Array<String>) -> Unit,
    setBarVisible: (Boolean) -> Unit
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var canBrowse by remember { mutableStateOf(PermissionManager.canBrowseMedia(context)) }

    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canBrowse = PermissionManager.canBrowseMedia(context)
                viewModel.refresh()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.isBrowsing) { setBarVisible(!state.isBrowsing) }
    BackHandler(enabled = state.isBrowsing) {
        when {
            state.selected.isNotEmpty() -> viewModel.clearSelection()
            state.search != null && state.open != null -> viewModel.search(null)
            else -> viewModel.close()
        }
    }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        canBrowse = PermissionManager.canBrowseMedia(context)
        if (canBrowse) viewModel.refresh() else openSettingsIfBlocked(context)
    }

    if (state.isBrowsing) {
        FolderContent(state, viewModel, onSend)
    } else {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Files", Modifier.padding(top = 4.dp)) {
                IconAction(AirLinkIcons.Search, "Search files", { viewModel.search("") })
            }
            Column(Modifier.verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = LocalTabBarSpace.current)) {
                Folder.entries.forEach { folder ->
                    val files = state.folders[folder]
                    if (!folder.needsAccess || canBrowse) {
                        CategoryRow(
                            iconFor(folder),
                            folder.title,
                            files?.let { describeCount(folder, it.size) }.orEmpty(),
                            files?.sumOf { it.sizeBytes }?.takeIf { it > 0 }?.let { formatSize(it) }
                        ) { viewModel.open(folder) }
                    }
                }
                pickerCategories.forEach { category ->
                    CategoryRow(category.icon, category.name, "Opens the file picker", null) {
                        onPickFiles(category.mimeTypes.toTypedArray())
                    }
                }
                if (!canBrowse) {
                    EmptyState(
                        AirLinkIcons.Folder,
                        "Let AirLink see your media",
                        "Then you can browse pictures, videos and music here. Without it you can still pick files when you send.",
                        Modifier.padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp)
                    )
                    PrimaryButton(
                        "Allow access",
                        { permission.launch(PermissionManager.mediaPermissions.toTypedArray()) },
                        Modifier.padding(horizontal = 24.dp).padding(bottom = 24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(icon: ImageVector, title: String, detail: String, size: String?, onClick: () -> Unit) {
    val colors = AirLinkTheme.colors
    InfoRow(
        icon, title, detail,
        Modifier.clickable(role = Role.Button, onClick = onClick).heightIn(min = 76.dp).padding(horizontal = 24.dp)
    ) {
        if (size != null) Text(size, style = AirLinkTheme.type.bodyMedium, color = colors.textSecondary)
        Icon(AirLinkIcons.ChevronRight, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun FolderContent(state: FilesState, viewModel: FilesViewModel, onSend: (List<String>) -> Unit) {
    val colors = AirLinkTheme.colors
    val selected = state.selectedFiles
    Column(Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
        ScreenHeader(
            when {
                selected.isNotEmpty() -> "${selected.size} selected"
                state.open != null -> state.open.title
                else -> "Search"
            },
            Modifier.padding(top = 4.dp),
            onBack = viewModel::close
        ) {
            when {
                selected.isNotEmpty() -> IconAction(AirLinkIcons.Close, "Clear selection", viewModel::clearSelection)
                state.search == null -> IconAction(AirLinkIcons.Search, "Search files", { viewModel.search("") })
            }
        }
        if (state.search != null) SearchField(state.search, viewModel::search)

        val files = state.visibleFiles
        if (files.isEmpty() && (state.open == null || state.open in state.folders)) {
            EmptyState(
                state.open?.let(::iconFor) ?: AirLinkIcons.Search,
                if (state.search.isNullOrBlank()) "No files" else "Nothing found",
                when {
                    !state.search.isNullOrBlank() -> "Try another part of the name."
                    state.open == Folder.RECEIVED -> "Files you receive with AirLink show up here."
                    else -> "Files on this phone show up here."
                },
                Modifier.weight(1f).padding(24.dp).padding(top = 40.dp)
            )
        } else {
            LazyColumn(Modifier.weight(1f)) {
                if (state.search == null) {
                    item {
                        Text(
                            if (state.open == Folder.APPS) "Only send apps you’re allowed to share" else "Newest first",
                            style = AirLinkTheme.type.bodyMedium,
                            color = colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                        )
                    }
                }
                items(files, key = { it.uri }) { file ->
                    val isSelected = file.uri in state.selected
                    val app = appPackageOf(file.uri)
                    FileRow(
                        file.name,
                        if (app != null) formatSize(file.sizeBytes) else "${formatSize(file.sizeBytes)}, ${relativeDay(file.modifiedMs)}",
                        Modifier
                            .toggleable(isSelected, role = Role.Checkbox) { viewModel.toggle(file.uri) }
                            .padding(horizontal = 24.dp),
                        minHeight = 64.dp,
                        leading = app?.let { { AppIcon(it) } }
                    ) { SelectionMark(isSelected) }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().background(colors.surface)) {
                HorizontalDivider(color = colors.outlineVariant)
                PrimaryButton(
                    "Send ${if (selected.all { appPackageOf(it.uri) != null }) describeCount(Folder.APPS, selected.size) else formatFileCount(selected.size)}, ${formatSize(selected.sumOf { it.sizeBytes })}",
                    {
                        onSend(selected.map { it.uri })
                        viewModel.close()
                    },
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    AirLinkIcons.ArrowUp
                )
            }
        }
    }
}

private fun describeCount(folder: Folder, count: Int): String = when {
    folder != Folder.APPS -> if (count == 0) "No files" else formatFileCount(count)
    count == 0 -> "No apps"
    count == 1 -> "1 app"
    else -> "$count apps"
}

@Composable
private fun AppIcon(packageName: String) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(null, packageName) {
        value = withContext(Dispatchers.IO) {
            // Uninstalled since the list was read.
            runCatching { context.packageManager.getApplicationIcon(packageName).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(36.dp)) { icon?.let { Image(it, contentDescription = null, Modifier.size(36.dp)) } }
}

@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit) {
    val colors = AirLinkTheme.colors
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text("File name", style = AirLinkTheme.type.bodyLarge, color = colors.textSecondary)
                BasicTextField(
                    value, onValueChange,
                    singleLine = true,
                    textStyle = AirLinkTheme.type.bodyLarge.copy(color = colors.text),
                    cursorBrush = SolidColor(colors.linkText),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus)
                )
            }
        }
        HorizontalDivider(thickness = 2.dp, color = colors.linkMid)
    }
}

private fun relativeDay(millis: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.DAY_IN_MILLIS, DateUtils.FORMAT_ABBREV_MONTH)
        .toString().replaceFirstChar { it.lowercase() }

/** After two refusals Android stops asking, so only system settings can allow it. */
private fun openSettingsIfBlocked(context: Context) {
    val activity = context as? Activity ?: return
    if (PermissionManager.mediaPermissions.any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }) return
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    )
}
