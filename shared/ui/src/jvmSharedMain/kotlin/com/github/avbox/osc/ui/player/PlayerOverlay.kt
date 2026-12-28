package com.github.avbox.osc.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.player.state.ParamsChoice
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.player.state.SubtitleSearchSheetState
import com.github.avbox.osc.player.state.SubtitleSheetState
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.platform.screenHeightDp
import com.github.avbox.osc.ui.platform.screenWidthDp
import com.github.avbox.osc.util.AppLog
import com.github.avbox.shared.ui.resources.*
import com.github.avbox.osc.player.gesture.VideoGestureHandler
import com.github.avbox.osc.player.gesture.VideoGestureSession
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun PlayerOverlay(
    state: PlayerUiState,
    actions: PlayerActions,
    decodeChoice: ParamsChoice,
    gestureHandler: VideoGestureHandler,
    gestureSession: (width: Int, height: Int, screenWidth: Int, downY: Float) -> VideoGestureSession,
    onTapPending: () -> Unit,
    tipIndicatorSize: Dp? = null,
    subtitleSheet: @Composable (SubtitleSheetState, () -> Unit) -> Unit = { _, _ -> },
    subtitleSearchSheet: @Composable (SubtitleSearchSheetState, () -> Unit) -> Unit = { _, _ -> },
    loadingVisibleOverride: Boolean? = null,
    chromeUnloadWhenHidden: Boolean = false,
    showCast: Boolean = true,
) {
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
            PlayerBottomBar(state, actions, showCast = showCast)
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

        state.selectDialog?.let { dialogState ->
            PlayerSelectDialog(
                dialogState = dialogState,
                onDismiss = state::dismissSelectDialog,
            )
        }

        state.paramsSheet?.let { sheet ->
            PlayerParamsSheet(
                sheet = sheet,
                decodeChoice = decodeChoice,
                tab = state.paramsTab,
                onTabSelected = state::selectParamsTab,
                osdVisible = state.infoOsdVisible,
                onToggleOsd = actions::onInfoOsdClicked,
                slideFromEnd = screenOrientationLandscape(),
                onDismiss = state::dismissParamsSheet,
            )
        }

        state.danmuSettingSheet?.let { sheet ->
            DanmuSettingSheet(sheet) { state.dismissDanmuSettingSheet() }
        }
        state.danmuSearchSheet?.let { sheet ->
            DanmuSearchSheet(sheet) { state.dismissDanmuSearchSheet() }
        }
        state.subtitleSheet?.let { sheet ->
            subtitleSheet(sheet) { state.dismissSubtitleSheet() }
        }
        state.subtitleSearchSheet?.let { sheet ->
            subtitleSearchSheet(sheet) { state.dismissSubtitleSearchSheet() }
        }
    }

    PlayerOverlayEffects(state, actions)
}

@Composable
fun PlayerOverlayEffects(state: PlayerUiState, actions: PlayerActions) {
    LaunchedEffect(state.seekHintVisible, state.seekHintText) {
        if (state.seekHintVisible) {
            delay(1000)
            actions.hideSeekHint()
        }
    }
    LaunchedEffect(state.slideHintVisible, state.slideHintText) {
        if (state.slideHintVisible) {
            delay(1000)
            actions.hideSlideHint()
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { actions.refreshSystemInfo() }
                .onFailure { AppLog.e("echo-osd-refresh-failed: $it") }
            delay(1000)
        }
    }
}

private const val PLAYER_DESIGN_WIDTH = 1280f

@Composable
private fun playerMmScale(): Float {
    val container = LocalWindowInfo.current.containerSize
    val longEdgePx = if (container.width > 0 && container.height > 0) {
        maxOf(container.width, container.height).toFloat()
    } else {
        maxOf(screenWidthDp(), screenHeightDp()) * LocalDensity.current.density
    }
    return if (longEdgePx > 0f) longEdgePx / PLAYER_DESIGN_WIDTH else 1f
}

@Composable
fun playerDim(mm: Float): Dp {
    val px = mm * playerMmScale()
    val pxInt = if (px == 0f) 0 else px.roundToInt().coerceAtLeast(1)
    return with(LocalDensity.current) { pxInt.toFloat().toDp() }
}

@Composable
fun playerTextSize(mm: Float): TextUnit {
    val px = mm * playerMmScale()
    val safePx = if (px.isFinite()) px.coerceAtLeast(0f) else 0f
    return with(LocalDensity.current) { safePx.toSp() }
}

@Composable
fun playerEdgePadding(): Dp =
    if (screenWidthDp() >= 600) 40.dp else 16.dp

@Composable
fun PlayerMenuButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    textColor: Color = Color.White,
    textSizeMm: Float = PlayerDims.TS_20,
) {
    var pressed by remember { mutableStateOf(false) }
    val buttonModifier = modifier
        .pointerInput(onClick, onLongClick) {
            detectTapGestures(
                onPress = {
                    pressed = true
                    tryAwaitRelease()
                    pressed = false
                },
                onTap = { onClick() },
                onLongPress = onLongClick?.let { cb -> { cb() } },
            )
        }
        .background(
            if (pressed) Color.White.copy(alpha = 0.16f) else Color.Transparent,
            RoundedCornerShape(playerDim(PlayerDims.VS_5)),
        )
        .padding(horizontal = playerDim(PlayerDims.VS_10), vertical = playerDim(PlayerDims.VS_5))
    Text(
        text = text,
        color = textColor,
        fontSize = playerTextSize(textSizeMm),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        fontWeight = if (pressed) FontWeight.Bold else FontWeight.Medium,
        modifier = buttonModifier,
    )
}

const val ICON_TO_BOX_RATIO = PlayerDims.VS_40 / PlayerDims.VS_70

private const val PILL_MAX_ICONS = 8

@Composable
fun playerIconBox(availableWidth: Dp): Dp {
    val gap = playerDim(PlayerDims.VS_8)
    return minOf(
        playerDim(PlayerDims.VS_70),
        (availableWidth - gap * (PILL_MAX_ICONS + 1)) / PILL_MAX_ICONS,
    ).coerceAtLeast(1.dp)
}
