package com.github.avbox.osc.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.player.gesture.VideoGestureHandler
import com.github.avbox.osc.player.gesture.VideoGestureSession
import com.github.avbox.osc.player.state.ParamsChoice
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.ui.platform.screenWidthDp
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.player_fullscreen
import com.github.avbox.shared.ui.resources.player_ic_fullscreen
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiPlayerOverlay(
    state: PlayerUiState,
    actions: PlayerActions,
    decodeChoice: ParamsChoice,
    gestureHandler: VideoGestureHandler,
    gestureSession: (width: Int, height: Int, screenWidth: Int, downY: Float) -> VideoGestureSession,
    onTapPending: () -> Unit,
    tipIndicatorSize: Dp? = null,
    loadingVisibleOverride: Boolean? = null,
    chromeUnloadWhenHidden: Boolean = false,
    showCast: Boolean = true,
) {
    if (state.pipMode) return
    val screenWidthPx = with(LocalDensity.current) { screenWidthDp().dp.toPx().roundToInt() }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .videoGestureLayer(
                handler = gestureHandler,
                sessionProvider = { size, downY ->
                    val sizeW = size.width
                    val sizeH = size.height
                    if (playerGestureSessionBlocked(state.overlayPanelOpen, sizeW, sizeH)) {
                        null
                    } else {
                        gestureSession(sizeW, sizeH, screenWidthPx, downY)
                    }
                },
                onTapPending = onTapPending,
            ),
    ) {
        val iconBox = playerIconBox(maxWidth - playerEdgePadding() * 2)
        PlayerTipLayer(state, tipIndicatorSize)
        PlayerSlideVisibility(
            visible = playerTopBarVisible(state.topLeftVisible, state.topRightVisible, state.previewMode),
            fromTop = true,
            unloadWhenHidden = chromeUnloadWhenHidden,
        ) {
            PlayerTopBar(state, actions, showCast = showCast)
        }
        PlayerSlideVisibility(
            visible = state.controlsVisible,
            fromTop = false,
            modifier = Modifier.align(Alignment.BottomCenter),
            unloadWhenHidden = chromeUnloadWhenHidden,
        ) {
            PlayerBottomBar(state, actions, showCast = showCast, showTimeMarks = true)
        }
        PlayerSlideHint(state)
        PlayerSeekHint(state)
        val loadingVisible = loadingVisibleOverride ?: state.loadingVisible
        PlayerFadeVisibility(
            visible = loadingVisible && !state.tipVisible,
            enterMs = PLAYER_OSD_IN_MS,
            exitMs = if (state.tipVisible) 0 else PLAYER_OSD_OUT_MS,
        ) {
            PlayerLoadingLayer(state, loadingVisible)
        }
        PlayerNetSpeedCenter(state)
        PlayerSideButtons(state, actions, iconBox)
        if (state.inlineMode) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = playerEdgePadding(), bottom = 5.dp)
                    .size(TopBarActionSize)
                    .playerPressEffect(onTap = actions::onFullscreenClicked),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(Res.drawable.player_ic_fullscreen),
                    contentDescription = stringResource(Res.string.player_fullscreen),
                    modifier = Modifier.size(TopBarActionIconSize),
                )
            }
        }
        PlayerFadeVisibility(
            visible = state.infoOsdVisible,
            enterMs = PLAYER_OSD_IN_MS,
            exitMs = PLAYER_OSD_OUT_MS,
        ) {
            PlayerInfoOsd(state, actions, maxWidth)
        }
        PlayerSpeedBoostHint(state)

        CouiPlayerSelectSheet(
            payload = state.selectDialog,
            onDismiss = state::dismissSelectDialog,
        )
        CouiPlayerParamsSheet(
            payload = state.paramsSheet,
            decodeChoice = decodeChoice,
            tab = state.paramsTab,
            onTabSelected = state::selectParamsTab,
            osdVisible = state.infoOsdVisible,
            onToggleOsd = actions::onInfoOsdClicked,
            onDismiss = state::dismissParamsSheet,
        )
        CouiDanmuSettingSheet(
            payload = state.danmuSettingSheet,
            onDismiss = state::dismissDanmuSettingSheet,
        )
        CouiDanmuSearchSheet(
            payload = state.danmuSearchSheet,
            onDismiss = state::dismissDanmuSearchSheet,
        )
        CouiSubtitleSheet(
            payload = state.subtitleSheet,
            onDismiss = state::dismissSubtitleSheet,
        )
        CouiSubtitleSearchSheet(
            payload = state.subtitleSearchSheet,
            onDismiss = state::dismissSubtitleSearchSheet,
        )
    }

    PlayerOverlayEffects(state, actions)
}
