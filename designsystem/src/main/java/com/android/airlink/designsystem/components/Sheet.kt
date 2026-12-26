package com.android.airlink.designsystem.components

import android.graphics.Color
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.android.airlink.designsystem.theme.AirLinkTheme
import com.android.airlink.designsystem.theme.Motion

/**
 * A sheet that slides up from the bottom. It stays until [value] becomes null, and keeps showing
 * the last value while it slides away. [onDismiss] is null while it can't be dismissed.
 * [overlay] covers the whole screen.
 */
@Composable
fun <T : Any> BottomSheet(
    value: T?,
    onDismiss: (() -> Unit)?,
    overlay: @Composable (T) -> Unit = {},
    content: @Composable ColumnScope.(T) -> Unit
) {
    var shown by remember { mutableStateOf(value) }
    val visible = remember { MutableTransitionState(false) }
    if (value != null) shown = value
    visible.targetState = value != null
    LaunchedEffect(visible.isIdle, visible.currentState) {
        if (visible.isIdle && !visible.currentState && !visible.targetState) shown = null
    }
    val current = shown ?: return

    Dialog(
        onDismissRequest = { onDismiss?.invoke() },
        // The window is made full screen below. With usePlatformDefaultWidth = false Compose would
        // shrink it again to the area without the system bars.
        properties = DialogProperties(usePlatformDefaultWidth = true, decorFitsSystemWindows = false)
    ) {
        val colors = AirLinkTheme.colors
        val view = LocalView.current
        SideEffect {
            (view.parent as? DialogWindowProvider)?.window?.run {
                // The scrim below replaces the system one, so that it can fade with the sheet.
                setDimAmount(0f)
                setWindowAnimations(0)
                // Dialogs leave out the system bars and the camera cutout by default, and the scrim
                // has to cover those too.
                addFlags(
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS
                )
                statusBarColor = Color.TRANSPARENT
                navigationBarColor = Color.TRANSPARENT
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    attributes = attributes.apply {
                        fitInsetsTypes = 0
                        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    }
                }
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                WindowCompat.getInsetsController(this, view).run {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = !colors.isDark
                }
            }
        }
        val reduced = AirLinkTheme.reducedMotion
        Box(Modifier.fillMaxSize()) {
            AnimatedVisibility(visible, enter = fadeIn(tween(360)), exit = fadeOut(tween(200))) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(colors.scrim)
                        .pointerInput(onDismiss) { detectTapGestures { onDismiss?.invoke() } }
                )
            }
            AnimatedVisibility(
                visible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (reduced) fadeIn(tween(150)) else slideInVertically(tween(360, easing = Motion.Emphasized)) { it },
                exit = if (reduced) fadeOut(tween(150)) else slideOutVertically(tween(200, easing = Motion.Emphasized)) { it }
            ) {
                CompositionLocalProvider(LocalContentColor provides colors.text) {
                    Column(
                        modifier = Modifier
                            .statusBarsPadding()
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                            .background(colors.surface)
                            // Keeps taps on the sheet from reaching the scrim.
                            .pointerInput(Unit) { detectTapGestures { } }
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp)
                    ) { content(current) }
                }
            }
            overlay(current)
        }
    }
}
