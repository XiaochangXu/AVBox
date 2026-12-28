package com.github.avbox.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.gesture.VideoGestureHandler
import com.github.avbox.osc.player.gesture.VideoGestureSession
import com.github.avbox.osc.player.state.ParamsChoice
import com.github.avbox.osc.player.state.ParamsSheetState
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.ui.DetailHost
import com.github.avbox.osc.ui.DetailUiState
import com.github.avbox.osc.ui.EpisodeSheet
import com.github.avbox.osc.ui.player.DanmuCanvas
import com.github.avbox.osc.ui.player.DanmuClockSample
import com.github.avbox.osc.ui.player.PlayerDims
import com.github.avbox.osc.ui.player.PlayerOverlay
import com.github.avbox.osc.ui.player.PlayerSeekHint
import com.github.avbox.osc.ui.player.PlayerTipLayer
import com.github.avbox.osc.ui.player.playerDim
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_live
import com.github.avbox.shared.ui.resources.common_pause
import com.github.avbox.shared.ui.resources.common_play
import com.github.avbox.shared.ui.resources.player_decode_hard
import com.github.avbox.shared.ui.resources.player_decode_soft
import com.github.avbox.shared.ui.resources.player_ic_close
import com.github.avbox.shared.ui.resources.player_ic_fullscreen
import com.github.avbox.shared.ui.resources.player_ic_pause
import com.github.avbox.shared.ui.resources.player_ic_play
import java.awt.Cursor
import java.awt.Point
import java.awt.Toolkit
import java.awt.image.BufferedImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
internal fun DesktopPipContent(
    ui: DesktopPlayerUi,
    actions: DesktopPipWindow.Actions,
    playerActions: PlayerActions,
    gestureHandler: VideoGestureHandler,
    subtitleController: DesktopSubtitleController,
    subtitleSheetHost: DesktopSubtitleSheetHost,
) {
    val tapScope = rememberCoroutineScope()
    val tapConfirm = remember(gestureHandler, tapScope) { TapConfirmScheduler(tapScope, gestureHandler) }
    DisposableEffect(tapConfirm) { onDispose { tapConfirm.cancel() } }
    val decodeHard = stringResource(Res.string.player_decode_hard)
    val decodeSoft = stringResource(Res.string.player_decode_soft)
    val decodeChoice = ParamsChoice(
        options = listOf(decodeHard, decodeSoft),
        selected = if (ui.hwdec) 0 else 1,
        onSelect = { index -> DesktopPlayer.setHwdec(index == 0) },
    )
    val scaleLabels = videoScaleLabels()

    LaunchedEffect(ui.paramsRequest) {
        if (ui.paramsRequest <= ui.paramsHandled) return@LaunchedEffect
        ui.paramsHandled = ui.paramsRequest
        val speedIndex = ParamsSpeedOptions.indexOfFirst { Math.abs(it - ui.speed) < 0.01f }.coerceAtLeast(0)
        ui.state.openParamsSheet(
            ParamsSheetState(
                speed = ParamsChoice(
                    options = ParamsSpeedOptions.map { formatSpeed(it) },
                    selected = speedIndex,
                    onSelect = { index ->
                        ParamsSpeedOptions.getOrNull(index)?.let { DesktopPlayer.setSpeed(it) }
                        ui.requestParams()
                    },
                ),
                player = ParamsChoice(listOf(ParamsKernelLabel), 0) {},
                scale = ParamsChoice(
                    options = scaleLabels,
                    selected = DesktopVideoScale.entries.indexOf(ui.videoScale).coerceAtLeast(0),
                    onSelect = { index ->
                        DesktopVideoScale.entries.getOrNull(index)?.let { target ->
                            DesktopPlayer.setVideoScale(target)
                        }
                        ui.requestParams()
                    },
                ),
                picture = null,
                timeStartText = DesktopPlayer.skipStartText(),
                timeEndText = DesktopPlayer.skipEndText(),
                onSetTimeStart = { playerActions.onTimeStartClicked() },
                onSetTimeEnd = { playerActions.onTimeEndClicked() },
                onResetTime = { playerActions.onTimeResetClicked() },
            ),
        )
    }

    LaunchedEffect(ui.controlsVisible, ui.paused, ui.interactionTick) {
        if (ui.controlsVisible && !ui.paused) {
            delay(CONTROLS_IDLE_MS)
            ui.controlsVisible = false
        }
    }

    LaunchedEffect(ui.tip, ui.tipError, ui.tipLoading) {
        if (ui.tip.isNotEmpty() && !ui.tipError && !ui.tipLoading) {
            delay(TIP_IDLE_MS)
            ui.clearTip()
        }
    }

    LaunchedEffect(ui.fullscreen, ui.state.seekHintVisible, ui.state.seekHintText) {
        if (!ui.fullscreen && ui.state.seekHintVisible) {
            delay(SEEK_HINT_IDLE_MS)
            playerActions.hideSeekHint()
        }
    }

    val hideCursor = ui.fullscreen && !ui.paused && !ui.controlsVisible && !ui.tipVisible &&
        !ui.state.locked && !ui.state.overlayPanelOpen &&
        !ui.subtitlePanel.sheetOpen && !ui.subtitlePanel.open
    val cursorIcon = if (hideCursor) blankPointerIcon else arrowPointerIcon

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (ui.directVideo && !ui.videoSuspended) Color.Transparent else Color.Black)
            .clip(RoundedCornerShape(if (ui.fullscreen) 0.dp else CORNER_DP.dp))
            .onSizeChanged { actions.onSurfaceSize(it.width, it.height) }
            .pointerHoverIcon(cursorIcon)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    var lastBumpAt = 0L
                    var anchorX = Float.NaN
                    var anchorY = Float.NaN
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type != PointerEventType.Move) continue
                        val point = event.changes.firstOrNull()?.position ?: continue
                        // 首个事件只建立锚点；位移按累计距离算，Windows 上单事件位移普遍 < 1px
                        if (anchorX.isNaN() || anchorY.isNaN()) {
                            anchorX = point.x
                            anchorY = point.y
                            continue
                        }
                        if (hypot(point.x - anchorX, point.y - anchorY) < MOVE_REVEAL_MIN_PX) continue
                        val now = System.currentTimeMillis()
                        if (now - lastBumpAt < MOVE_REVEAL_INTERVAL_MS) continue
                        lastBumpAt = now
                        anchorX = point.x
                        anchorY = point.y
                        if (!ui.controlsVisible) ui.controlsVisible = true
                        ui.interactionTick++
                    }
                }
            },
    ) {
        VideoLayer(ui)
        if (ui.fullscreen && ui.danmuSessionOpen) {
            DanmuSlot(ui)
        }
        if (ui.state.tipVisible) {
            if (!ui.fullscreen) PlayerTipLayer(ui.state)
        } else if (ui.tipVisible) {
            TipLayer(ui)
        }
        if (ui.fullscreen) {
            PlayerOverlay(
                state = ui.state,
                actions = playerActions,
                decodeChoice = decodeChoice,
                gestureHandler = gestureHandler,
                gestureSession = { width, height, screenWidth, downY ->
                    VideoGestureSession(
                        inPlayback = ui.state.playState.isInPlaybackState,
                        canChangePosition = false,
                        enableInNormal = false,
                        fullScreen = true,
                        locked = ui.state.locked,
                        previewMode = false,
                        paused = ui.paused,
                        gestureEnabled = true,
                        verticalSlidingDisabled = true,
                        width = width,
                        height = height,
                        screenWidth = screenWidth,
                        edge = downY >= height - GESTURE_BOTTOM_EDGE_PX,
                        fromTopBand = downY <= GESTURE_TOP_BAND_PX,
                    )
                },
                onTapPending = { tapConfirm.schedule() },
                tipIndicatorSize = playerDim(PlayerDims.VS_70),
                loadingVisibleOverride = ui.loadingVisible,
                chromeUnloadWhenHidden = true,
                showCast = false,
            )
        } else {
            CompactOverlay(
                ui = ui,
                actions = actions,
            )
        }
        if (ui.fullscreen && ui.state.episodeSheetOpen) {
            val episodeVod = ui.state.sessionVod
            if (episodeVod != null) {
                EpisodeSheet(
                    state = DetailUiState(info = episodeVod, episodeSheetOpen = true),
                    host = DesktopEpisodeHost,
                    slideFromEnd = screenOrientationLandscape(),
                    showQuality = false,
                )
            }
        }
        if (ui.subtitlePanel.sheetOpen) {
            DesktopSubtitleSheet(
                internalCount = ui.subtitleTracks.size,
                onClose = subtitleSheetHost::onSheetClose,
                onDismissReady = subtitleSheetHost::onSheetDismissReady,
                onSelectInternal = subtitleSheetHost::onSheetSelectInternal,
                onSelectLocal = subtitleSheetHost::onSheetSelectLocal,
                onSelectRemote = subtitleSheetHost::onSheetSelectRemote,
                onApplyStyle = subtitleSheetHost::onSheetApplyStyle,
            )
        }
        if (ui.subtitlePanel.open) {
            DesktopSubtitlePanel(
                panel = ui.subtitlePanel,
                onClose = { subtitleController.close() },
                onSearch = { subtitleController.search(it) },
                onOpenRelease = { subtitleController.openRelease(it) },
                onPick = { subtitleController.pick(it) },
                onBack = { subtitleController.back() },
            )
        }
    }
}

@Composable
private fun CompactOverlay(
    ui: DesktopPlayerUi,
    actions: DesktopPipWindow.Actions,
) {
    val baseViewConfiguration = LocalViewConfiguration.current
    val viewConfiguration = remember(baseViewConfiguration) {
        object : ViewConfiguration by baseViewConfiguration {
            override val doubleTapTimeoutMillis: Long = DESKTOP_DOUBLE_TAP_TIMEOUT_MS
        }
    }
    CompositionLocalProvider(LocalViewConfiguration provides viewConfiguration) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = {
                            ui.controlsVisible = true
                            ui.interactionTick++
                            if (!actions.wasJustActivated()) actions.onPlayPause()
                        },
                        onDoubleTap = {
                            actions.onToggleFullscreen()
                            ui.interactionTick++
                        },
                    )
                },
        ) {
            if (ui.loadingVisible && !ui.state.tipVisible) {
                LoadingLayer(ui)
            }
            if (ui.paused && ui.controlsVisible && !ui.loadingVisible && !ui.tipVisible) {
                CenterPlayButton {
                    actions.onPlayPause()
                    ui.interactionTick++
                }
            }
            if (ui.controlsVisible) {
                TitleBar(
                    ui = ui,
                    onClose = {
                        ui.interactionTick++
                        actions.onClose()
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                )
                ControlBar(
                    ui = ui,
                    actions = actions,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            FullscreenButton(
                onClick = {
                    ui.interactionTick++
                    actions.onToggleFullscreen()
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = FullscreenButtonBottom),
            )
            PlayerSeekHint(ui.state)
        }
    }
}

@Composable
private fun DanmuSlot(ui: DesktopPlayerUi) {
    val settings by DanmuSettingsStore.state.collectAsState()
    val items = ui.danmuItems
    if (items.isEmpty()) return
    val visible = (!ui.directVideo || !ui.videoSuspended) &&
        !ui.overlaySuspended &&
        !ui.windowMinimized &&
        !ui.tipLoading &&
        !ui.tipError
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fontPx = with(LocalDensity.current) { maxHeight.toPx() } * DANMU_FONT_RATIO
        DanmuCanvas(
            items = items,
            contentAspect = 0f,
            clock = {
                DanmuClockSample(
                    positionMs = ui.positionMs,
                    advancing = ui.playState == PlayState.PLAYING,
                    speed = ui.speed,
                )
            },
            settings = settings.toDesktopUi(),
            modifier = Modifier.fillMaxSize(),
            visible = visible,
            baseFontPx = fontPx,
        )
    }
}

@Composable
private fun VideoLayer(ui: DesktopPlayerUi) {
    if (ui.directVideo) return
    Canvas(Modifier.fillMaxSize()) {
        val tick = ui.frameTick
        if (tick < 0) return@Canvas
        val frame = ui.pullFrame() ?: return@Canvas
        if (frame.width <= 0 || frame.height <= 0) return@Canvas
        if (size.width <= 0f || size.height <= 0f) return@Canvas
        val scale = min(size.width / frame.width, size.height / frame.height)
        if (!scale.isFinite() || scale <= 0f) return@Canvas
        val bitmap = frame
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        drawImage(
            image = bitmap,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(bitmap.width, bitmap.height),
            dstOffset = IntOffset(
                ((size.width - width) / 2f).roundToInt(),
                ((size.height - height) / 2f).roundToInt(),
            ),
            dstSize = IntSize(width, height),
        )
    }
}

@Composable
private fun LoadingLayer(ui: DesktopPlayerUi) {
    val netSpeed = ui.state.netSpeedTopRight
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            modifier = Modifier.size(LoadingRingSize),
            color = Color.White,
            strokeWidth = LoadingStrokeWidth,
        )
        if (netSpeed.isNotBlank()) {
            Text(
                text = netSpeed,
                color = Color.White,
                fontSize = 10.sp,
                modifier = Modifier.offset(y = LoadingRingSize / 2 + 8.dp),
            )
        }
    }
}

@Composable
private fun CenterPlayButton(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.42f)),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = onClick) {
                Icon(
                    painter = painterResource(Res.drawable.player_ic_play),
                    contentDescription = stringResource(Res.string.common_play),
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun TitleBar(
    ui: DesktopPlayerUi,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                ),
            )
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val titleLine = when {
                ui.title.isBlank() -> ui.episode
                ui.episode.isBlank() -> ui.title
                else -> ui.title + " " + ui.episode
            }
            Text(
                text = titleLine,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (ui.state.videoSize.isNotEmpty()) {
                Text(
                    text = ui.state.videoSize,
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    maxLines = 1,
                )
            }
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(32.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.player_ic_close),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ControlBar(
    ui: DesktopPlayerUi,
    actions: DesktopPipWindow.Actions,
    modifier: Modifier,
) {
    var previewMs by remember { mutableFloatStateOf(-1f) }
    val displayedPosition = if (previewMs >= 0f) previewMs.toLong() else ui.positionMs
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.72f),
                ),
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = {
                    actions.onPlayPause()
                    ui.interactionTick++
                },
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    painter = painterResource(
                        if (ui.paused) Res.drawable.player_ic_play else Res.drawable.player_ic_pause,
                    ),
                    contentDescription = stringResource(
                        if (ui.paused) Res.string.common_play else Res.string.common_pause,
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            if (ui.live) {
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(Res.string.common_live),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                    modifier = Modifier.padding(end = 4.dp),
                )
            } else {
                Text(
                    text = formatTime(displayedPosition),
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 10.sp,
                )
                CompactSeekBar(
                    positionMs = ui.positionMs,
                    durationMs = ui.durationMs,
                    onPreview = { previewMs = it.toFloat() },
                    onCommit = { target ->
                        previewMs = -1f
                        actions.onSeek(target)
                        ui.interactionTick++
                    },
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                )
                Text(
                    text = formatTime(ui.durationMs),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                )
            }
        }
    }
}

@Composable
private fun FullscreenButton(
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(Res.drawable.player_ic_fullscreen),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun CompactSeekBar(
    positionMs: Long,
    durationMs: Long,
    onPreview: (Long) -> Unit,
    onCommit: (Long) -> Unit,
    modifier: Modifier,
) {
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val progress = when {
        dragFraction >= 0f -> dragFraction
        durationMs > 0 -> (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
        else -> 0f
    }
    Canvas(
        modifier
            .height(SeekTouchHeight)
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    if (durationMs <= 0) return@detectTapGestures
                    val target = (seekFraction(offset.x, size.width) * durationMs).toLong()
                    onPreview(target)
                    onCommit(target)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        if (durationMs > 0) {
                            dragFraction = seekFraction(offset.x, size.width)
                            onPreview((dragFraction * durationMs).toLong())
                        }
                    },
                    onDragEnd = {
                        val settled = dragFraction
                        dragFraction = -1f
                        if (settled >= 0f && durationMs > 0) {
                            onCommit((settled * durationMs).toLong())
                        }
                    },
                    onDragCancel = {
                        dragFraction = -1f
                    },
                ) { change, dragAmount ->
                    val base = dragFraction
                    if (durationMs > 0 && base >= 0f) {
                        dragFraction = (base + dragAmount / size.width).coerceIn(0f, 1f)
                        onPreview((dragFraction * durationMs).toLong())
                    }
                    change.consume()
                }
            },
    ) {
        val centerY = size.height / 2f
        val radius = SeekThumbRadius.toPx()
        val trackHeight = SeekTrackHeight.toPx()
        val startX = radius
        val endX = (size.width - radius).coerceAtLeast(startX + 1f)
        val playedX = startX + (endX - startX) * progress
        drawLine(
            color = Color.White.copy(alpha = 0.28f),
            start = Offset(startX, centerY),
            end = Offset(endX, centerY),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.White,
            start = Offset(startX, centerY),
            end = Offset(playedX, centerY),
            strokeWidth = trackHeight,
            cap = StrokeCap.Round,
        )
        drawCircle(
            color = Color.White,
            radius = radius,
            center = Offset(playedX, centerY),
        )
    }
}

private fun Density.seekFraction(x: Float, width: Int): Float {
    val radius = SeekThumbRadius.toPx()
    val trackWidth = (width - radius * 2).coerceAtLeast(1f)
    return ((x - radius) / trackWidth).coerceIn(0f, 1f)
}

@Composable
private fun TipLayer(ui: DesktopPlayerUi) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = ui.tip,
            color = if (ui.tipError) Color(0xFFFFB4AB) else Color.White,
            fontSize = 12.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.66f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

internal fun formatTime(positionMs: Long): String {
    val totalSeconds = positionMs.coerceAtLeast(0) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

internal fun formatSpeed(speed: Float): String {
    val rounded = Math.round(speed * 100) / 100f
    return if (rounded == rounded.toInt().toFloat()) {
        "${rounded.toInt()}.0x"
    } else {
        "${rounded}x"
    }
}

private val ParamsSpeedOptions = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)

private const val ParamsKernelLabel = "MPV"

private val LoadingRingSize = 28.dp

private val LoadingStrokeWidth = LoadingRingSize / 10

private val SeekTrackHeight = 4.dp

private val SeekThumbRadius = 5.dp

private val SeekTouchHeight = 20.dp

private val FullscreenButtonBottom = 38.dp

private const val CORNER_DP = 16

private const val CONTROLS_IDLE_MS = 3_000L

private val arrowPointerIcon: PointerIcon by lazy { PointerIcon(Cursor.getDefaultCursor()) }

private val blankPointerIcon: PointerIcon by lazy {
    runCatching {
        val image = BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB)
        PointerIcon(Toolkit.getDefaultToolkit().createCustomCursor(image, Point(0, 0), "avbox-blank"))
    }.getOrElse { arrowPointerIcon }
}

private const val TIP_IDLE_MS = 2_000L

private const val SEEK_HINT_IDLE_MS = 1_000L

private const val MOVE_REVEAL_INTERVAL_MS = 300L

private const val MOVE_REVEAL_MIN_PX = 6f

private const val GESTURE_BOTTOM_EDGE_PX = 96f

private object DesktopEpisodeHost : DetailHost {

    override fun onEpisodeClick(index: Int) {
        DesktopPlayer.playEpisode(index)
    }

    override fun onEpisodeSheetDismiss() {
        DesktopPlayer.setEpisodeSheetOpen(false)
    }
}

private const val GESTURE_TOP_BAND_PX = 72f

private const val DANMU_FONT_RATIO = 0.035f

private class TapConfirmScheduler(
    private val scope: CoroutineScope,
    private val handler: VideoGestureHandler,
) {

    private var job: Job? = null

    fun schedule() {
        job?.cancel()
        job = scope.launch {
            delay(handler.doubleTapTimeoutMs)
            handler.markSingleTapConfirmed()
        }
    }

    fun cancel() {
        job?.cancel()
        job = null
    }
}
