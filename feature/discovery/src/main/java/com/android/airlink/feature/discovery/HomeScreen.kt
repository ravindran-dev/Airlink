package com.android.airlink.feature.discovery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme

enum class HomeTab(val label: String) { SEND("Send"), HISTORY("History"), FILES("Files") }

/** The three tabs. [send] and [files] can hide the bar by reporting that they need the space. */
@Composable
fun HomeScreen(
    send: @Composable () -> Unit,
    history: @Composable () -> Unit,
    files: @Composable (setBarVisible: (Boolean) -> Unit) -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.SEND) }
    var filesWantBar by remember { mutableStateOf(true) }
    val saved = rememberSaveableStateHolder()
    BackHandler(enabled = tab != HomeTab.SEND) { tab = HomeTab.SEND }

    Column(Modifier.fillMaxSize().background(AirLinkTheme.colors.background).safeDrawingPadding()) {
        Crossfade(tab, Modifier.weight(1f), tween(150, easing = LinearEasing), label = "tab") { shown ->
            saved.SaveableStateProvider(shown) {
                when (shown) {
                    HomeTab.SEND -> send()
                    HomeTab.HISTORY -> history()
                    HomeTab.FILES -> files { filesWantBar = it }
                }
            }
        }
        if (tab != HomeTab.FILES || filesWantBar) TabBar(tab) { tab = it }
    }
}

@Composable
private fun TabBar(selected: HomeTab, onSelect: (HomeTab) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).selectableGroup()
    ) {
        HomeTab.entries.forEach { tab ->
            TabItem(tab, tab == selected, Modifier.weight(1f)) { onSelect(tab) }
        }
    }
}

@Composable
private fun TabItem(tab: HomeTab, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = AirLinkTheme.colors
    val tint = if (selected) colors.text else colors.textSecondary
    Column(
        modifier = modifier
            .selectable(
                selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .heightIn(min = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier
                .size(60.dp, 32.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) colors.surfaceHigh else Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Icon(iconFor(tab, selected), contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
        }
        Text(tab.label, style = AirLinkTheme.type.labelMedium, color = tint)
    }
}

private fun iconFor(tab: HomeTab, selected: Boolean): ImageVector = when (tab) {
    HomeTab.SEND -> if (selected) AirLinkIcons.SendFilled else AirLinkIcons.Send
    HomeTab.HISTORY -> AirLinkIcons.History
    HomeTab.FILES -> if (selected) AirLinkIcons.FolderFilled else AirLinkIcons.Folder
}
