package com.android.airlink.feature.discovery

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.android.airlink.designsystem.components.GlassTab
import com.android.airlink.designsystem.components.GlassTabBar
import com.android.airlink.designsystem.components.LocalTabBarSpace
import com.android.airlink.designsystem.components.captureForGlassBar
import com.android.airlink.designsystem.components.glassTabBarHeight
import com.android.airlink.designsystem.components.rememberGlassBarBackdrop
import com.android.airlink.designsystem.icons.AirLinkIcons
import com.android.airlink.designsystem.theme.AirLinkTheme

enum class HomeTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon) {
    SEND("Send", AirLinkIcons.Send, AirLinkIcons.SendFilled),
    HISTORY("History", AirLinkIcons.History),
    FILES("Files", AirLinkIcons.Folder, AirLinkIcons.FolderFilled)
}

/** The three tabs, with a floating bar over them. [files] can hide the bar when it needs the space. */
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

    val isBarVisible = tab != HomeTab.FILES || filesWantBar
    val backdrop = rememberGlassBarBackdrop()
    val barSpace = glassTabBarHeight() + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .captureForGlassBar(backdrop)
                .background(AirLinkTheme.colors.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
        ) {
            CompositionLocalProvider(LocalTabBarSpace provides barSpace) {
                Crossfade(tab, Modifier.fillMaxSize(), tween(150, easing = LinearEasing), label = "tab") { shown ->
                    saved.SaveableStateProvider(shown) {
                        when (shown) {
                            HomeTab.SEND -> send()
                            HomeTab.HISTORY -> history()
                            HomeTab.FILES -> files { filesWantBar = it }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            isBarVisible,
            Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(140)) + slideInVertically(tween(180)) { it / 5 },
            exit = fadeOut(tween(100)) + slideOutVertically(tween(150)) { it / 5 }
        ) {
            GlassTabBar(
                tabs = HomeTab.entries.map { GlassTab(it.label, it.icon, it.selectedIcon) },
                selected = tab.ordinal,
                onSelect = { tab = HomeTab.entries[it] },
                backdrop = backdrop
            )
        }
    }
}
