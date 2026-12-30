package com.github.avbox.osc.ui.player

import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import com.github.avbox.osc.player.controller.VideoPlayerController
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.state.VideoRect
import com.github.avbox.osc.ui.settings.AppThemeHost

@Composable
internal fun PlayerSurfaceHost(controller: VideoPlayerController) {
    val videoRect = controller.state.videoRect
    val danmuAspect = if (videoRect.empty) 0f else videoRect.width.toFloat() / videoRect.height
    AppThemeHost(manageStatusBarIcons = false) {
        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged { controller.onHostSizeChanged(it.width, it.height) },
        ) {
            DanmuCanvas(
                items = controller.state.danmuItems,
                contentAspect = danmuAspect,
                clock = {
                    DanmuClockSample(
                        positionMs = controller.danmuPositionMs(),
                        advancing = controller.state.playState == PlayState.PLAYING,
                        speed = controller.danmuSpeed(),
                    )
                },
                settings = controller.state.danmuSettings,
                visible = controller.state.danmuVisible &&
                    !controller.state.inlineMode &&
                    !controller.state.pipMode,
                modifier = Modifier.fillMaxSize(),
            )
            Box(Modifier.videoRectLayout(controller.state.videoRect)) {
                AndroidView(
                    factory = { adopt(controller.subtitleView) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .graphicsLayer { alpha = if (controller.state.pipMode) 0f else 1f },
                )
            }
            AndroidView(
                factory = { adopt(controller.exoSubtitleView) },
                modifier = Modifier
                    .videoRectLayout(controller.state.videoRect)
                    .graphicsLayer { alpha = if (controller.state.pipMode) 0f else 1f },
            )
            AndroidView(
                factory = { adopt(controller.lyricView) },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (controller.state.pipMode) 0f else 1f },
            )
            if (controller.state.pipMode) {
                PlayerTipLayer(controller.state)
                if (!controller.state.tipVisible) {
                    PlayerLoadingLayer(controller.state)
                }
            }
            PlayerOverlayWithDecodeChoice(controller)
        }
    }
}

@Composable
private fun PlayerOverlayWithDecodeChoice(controller: VideoPlayerController) {
    val cfg = controller.playerConfig
    val codecFlow = controller.videoCodecFlow
    val decodeFlow = remember(cfg, codecFlow) { controller.config.decodeChoiceFlow(cfg) }
    val decodeChoice by decodeFlow.collectAsState(
        initial = remember(cfg) { controller.config.decodeChoiceNow(cfg) },
    )
    CouiPlayerOverlay(
        state = controller.state,
        actions = controller.actions,
        decodeChoice = decodeChoice,
        gestureHandler = controller.gestureHandler,
        gestureSession = { w, h, sw, y ->
            controller.gestureActions.beginSession(w, h, sw, y)
        },
        onTapPending = { controller.onGestureTapPending() },
        chromeUnloadWhenHidden = true,
    )
}

/**
 * AndroidView 会复用同一批 View 实例，重新挂载前先脱离旧 parent，
 * 否则抛 "The specified child already has a parent"。
 */
private fun <T : View> adopt(view: T): T {
    (view.parent as? ViewGroup)?.removeView(view)
    return view
}

private fun Modifier.videoRectLayout(rect: VideoRect): Modifier = layout { measurable, constraints ->
    val hostWidth = constraints.maxWidth
    val hostHeight = constraints.maxHeight
    if (rect.empty) {
        val placeable = measurable.measure(constraints)
        return@layout layout(hostWidth, hostHeight) { placeable.place(0, 0) }
    }
    val placeable = measurable.measure(Constraints.fixed(rect.width, rect.height))
    layout(hostWidth, hostHeight) { placeable.place(rect.left, rect.top) }
}
