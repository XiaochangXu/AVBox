package com.github.avbox.osc.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.ui.components.motionFastSpatialSpec
import com.github.avbox.osc.ui.components.mouseDragScroll
import com.github.avbox.osc.ui.platform.ParseListSource
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.util.PlayerTime.stringForTime
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

private const val SEEK_MAX = 1000

private const val SEEK_STEP_MS = 10_000L

private val PreviewPlayPauseBox = 40.dp

private const val SEEK_TRACK_DIM = 8f

private const val SEEK_THUMB_DIM = 10f

private const val SEEK_THUMB_ACTIVE_DIM = 16f

@Composable
fun PlayerBottomBar(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    showCast: Boolean = true,
) {
    val edge = playerEdgePadding()
    val portraitActions = !screenOrientationLandscape()
    val bottomPad = if (state.previewMode) {
        (16.dp + playerDim(PlayerDims.VS_30) / 2 - PreviewPlayPauseBox / 2).coerceAtLeast(0.dp)
    } else {
        6.dp
    }
    Column(
        modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.5f to Color.Black.copy(alpha = 0.35f),
                    1f to Color.Black.copy(alpha = 0.7f),
                )
            )
            .padding(start = edge, end = edge, top = 10.dp, bottom = bottomPad)
    ) {
        if (!state.previewMode && !state.inlineMode) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp)
            ) {
                PlayerTimePill(state = state, modifier = Modifier.align(Alignment.CenterStart))
                if (state.netSpeedTopRightVisible && state.netSpeedTopRight.isNotBlank()) {
                    PlayerInfoPill(modifier = Modifier.align(Alignment.CenterEnd)) {
                        Text(
                            text = state.netSpeedTopRight,
                            color = Color.White,
                            fontSize = playerTextSize(PlayerDims.TS_20),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (portraitActions && !state.inlineMode) {
            PlayerActionIcons(
                actions = actions,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                size = if (state.previewMode) TopBarActionSize else playerDim(PlayerDims.VS_70),
                iconSize = if (state.previewMode) TopBarActionIconSize else playerDim(PlayerDims.VS_40),
                spread = true,
                showCast = showCast,
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(
                end = when {
                    state.previewMode -> 44.dp
                    state.inlineMode -> TopBarActionSize + playerDim(PlayerDims.VS_10)
                    else -> 0.dp
                },
            ),
        ) {
            if (state.previewMode || state.inlineMode) {
                PreviewPlayPauseButton(state, actions)
            }

            if (state.previewMode) {
                CurrentTimeText(state)
            }
            PlayerSeekRow(
                state = state,
                actions = actions,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = if (state.previewMode) 8.dp else 0.dp),
            )
            if (state.previewMode) {
                Text(
                    text = stringForTime(state.duration),
                    color = Color.White,
                    fontSize = playerTextSize(PlayerDims.TS_20),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 48.dp),
                )
            }
            if (state.inlineMode) {
                Text(
                    text = stringForTime(state.seekPreviewOrPosition) + " / " + stringForTime(state.duration),
                    color = Color.White,
                    fontSize = playerTextSize(PlayerDims.TS_20),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(start = playerDim(PlayerDims.VS_10)),
                )
            }
        }

        if (!state.previewMode && !state.inlineMode) {
            PlayerActionRow(
                state = state,
                actions = actions,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (state.showParseRow && !state.previewMode && !state.inlineMode) {
            val parseList = remember(state.parseListVersion) { ParseListSource.provider() }
            val parseRowState = rememberLazyListState()
            Row(
                Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.player_menu_parse),
                    color = Color.White,
                    fontSize = playerTextSize(PlayerDims.TS_20),
                    maxLines = 1,
                    modifier = Modifier.padding(end = playerDim(PlayerDims.VS_10)),
                )
                LazyRow(
                    state = parseRowState,
                    modifier = Modifier.mouseDragScroll(parseRowState),
                    horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_5)),
                ) {
                    items(parseList.size) { index ->
                        val item = parseList[index]
                        PlayerMenuButton(
                            item.name.orEmpty(),
                            onClick = { actions.onParseSelected(index) },
                            textColor = if (item.isDefault) Color(0xFF02F8E1) else Color.White,
                            textSizeMm = PlayerDims.TS_20,
                        )
                    }
                }
            }
        }
    }
}

const val OVERLAY_PILL_ALPHA = 0.2f

@Composable
private fun PlayerActionRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val actionBox = playerDim(PlayerDims.VS_70)
    val actionIcon = playerDim(PlayerDims.VS_40)
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerTransportRow(state = state, actions = actions, modifier = Modifier.weight(1f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_12)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransportButton(
                iconRes = Res.drawable.player_ic_menu_episodes,
                contentDescription = stringResource(Res.string.detail_episodes),
                box = actionBox,
                iconSize = actionIcon,
                onClick = actions::onEpisodeClicked,
            )
            TransportButton(
                iconRes = Res.drawable.player_ic_params,
                contentDescription = stringResource(Res.string.player_menu_more),
                box = actionBox,
                iconSize = actionIcon,
                onClick = actions::onParamsClicked,
            )
        }
    }
}

private const val TRANSPORT_COUNT = 5

const val TRANSPORT_PLAY_PAUSE_TAG = "playerTransportPlayPause"

@Composable
private fun PlayerTransportRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val gap = playerDim(PlayerDims.VS_12)
    val preferred = playerDim(PlayerDims.VS_70)
    BoxWithConstraints(modifier) {
        val box = minOf(preferred, (maxWidth - gap * (TRANSPORT_COUNT - 1)) / TRANSPORT_COUNT)
            .coerceAtLeast(1.dp)
        val sideIcon = minOf(playerDim(PlayerDims.VS_40), box)
        val playing = state.playbackActive
        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransportButton(
                iconRes = Res.drawable.player_ic_replay_10,
                contentDescription = stringResource(Res.string.player_seek_back),
                box = box,
                iconSize = sideIcon,
                onClick = { actions.onSeekRelative(-SEEK_STEP_MS) },
            )
            TransportButton(
                iconRes = if (playing) Res.drawable.player_ic_pause else Res.drawable.player_ic_play,
                contentDescription = stringResource(if (playing) Res.string.common_pause else Res.string.common_play),
                box = box,
                iconSize = sideIcon,
                testTag = TRANSPORT_PLAY_PAUSE_TAG,
                onClick = actions::onPlayPauseClicked,
            )
            TransportButton(
                iconRes = Res.drawable.player_ic_forward_10,
                contentDescription = stringResource(Res.string.player_seek_forward),
                box = box,
                iconSize = sideIcon,
                onClick = { actions.onSeekRelative(SEEK_STEP_MS) },
            )
            TransportButton(
                iconRes = Res.drawable.player_ic_prev,
                contentDescription = stringResource(Res.string.player_prev_episode),
                box = box,
                iconSize = sideIcon,
                onClick = actions::onPreClicked,
            )
            TransportButton(
                iconRes = Res.drawable.player_ic_next,
                contentDescription = stringResource(Res.string.player_next_episode),
                box = box,
                iconSize = sideIcon,
                onClick = actions::onNextClicked,
            )
        }
    }
}

@Composable
private fun TransportButton(
    iconRes: DrawableResource,
    contentDescription: String,
    box: Dp,
    iconSize: Dp,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Box(
        Modifier.size(box),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier
                .size(iconSize)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .playerPressEffect(onTap = onClick),
        )
    }
}

@Composable
private fun PlayerInfoPill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier
            .background(Color.Black.copy(alpha = OVERLAY_PILL_ALPHA), RoundedCornerShape(50))
            .padding(
                horizontal = playerDim(PlayerDims.VS_10),
                vertical = playerDim(PlayerDims.VS_5),
            ),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun PlayerTimePill(state: PlayerUiState, modifier: Modifier = Modifier) {
    PlayerInfoPill(modifier) { TimeRangeText(state) }
}

@Composable
private fun TimeRangeText(state: PlayerUiState) {
    Text(
        text = stringForTime(state.seekPreviewOrPosition) + " / " + stringForTime(state.duration),
        color = Color.White,
        fontSize = playerTextSize(PlayerDims.TS_20),
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

@Composable
private fun CurrentTimeText(state: PlayerUiState, modifier: Modifier = Modifier) {
    Text(
        text = stringForTime(state.seekPreviewOrPosition),
        color = Color.White,
        fontSize = playerTextSize(PlayerDims.TS_20),
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        textAlign = TextAlign.End,
        modifier = modifier.widthIn(min = 48.dp),
    )
}

@Composable
private fun PreviewPlayPauseButton(state: PlayerUiState, actions: PlayerActions) {
    val playing = state.playbackActive
    Box(
        modifier = Modifier.size(PreviewPlayPauseBox),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(
                if (playing) Res.drawable.player_ic_pause else Res.drawable.player_ic_play
            ),
            contentDescription = stringResource(if (playing) Res.string.common_pause else Res.string.common_play),
            colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.9f)),
            modifier = Modifier
                .size(22.dp)
                .playerPressEffect(onTap = actions::onPlayPauseClicked),
        )
    }
}

@Composable
private fun PlayerSeekRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier,
) {
    var draggingLocal by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableStateOf(0f) }

    val thumbActive = draggingLocal || state.dragging
    val density = LocalDensity.current
    val trackHeightDp = playerDim(SEEK_TRACK_DIM)
    val thumbNormalDp = playerDim(SEEK_THUMB_DIM)
    val thumbActiveDp = playerDim(SEEK_THUMB_ACTIVE_DIM)
    val thumbRadiusDp = animateFloatAsState(
        targetValue = if (thumbActive) thumbActiveDp.value else thumbNormalDp.value,
        animationSpec = motionFastSpatialSpec<Float>(),
        label = "seekThumbRadius",
    ).value
    val thumbRadiusPx = with(density) { thumbRadiusDp.dp.toPx() }

    var seekModifier = modifier
        .height(playerDim(PlayerDims.VS_30))
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.type == PointerEventType.Scroll && state.duration > 0) {
                        val delta = event.changes.firstOrNull()?.scrollDelta ?: continue
                        val dir = when {
                            delta.y != 0f -> if (delta.y > 0) 1 else -1
                            delta.x != 0f -> if (delta.x > 0) 1 else -1
                            else -> continue
                        }
                        actions.onSeekStep(dir)
                        event.changes.forEach { it.consume() }
                    }
                }
            }
        }
        .pointerInput(Unit) {
            detectTapGestures { offset ->
                if (state.duration <= 0) return@detectTapGestures
                val target = (offset.x / size.width * SEEK_MAX).toInt().coerceIn(0, SEEK_MAX)
                actions.onSeekStarted()
                actions.onSeekPreview(target)
                actions.onSeekFinished(target)
            }
        }
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    if (state.duration > 0) {
                        actions.onSeekStarted()
                        draggingLocal = true
                        dragProgress = (offset.x / size.width * SEEK_MAX).coerceIn(0f, SEEK_MAX.toFloat())
                        actions.onSeekPreview(dragProgress.toInt())
                    }
                },
                onDragEnd = {
                    if (draggingLocal) {
                        actions.onSeekFinished(dragProgress.toInt())
                    }
                    draggingLocal = false
                },
                onDragCancel = {
                    if (draggingLocal) {
                        actions.onSeekCancelled()
                    }
                    draggingLocal = false
                },
            ) { change, dragAmount ->
                if (draggingLocal) {
                    dragProgress = (dragProgress + dragAmount / size.width * SEEK_MAX)
                        .coerceIn(0f, SEEK_MAX.toFloat())
                    actions.onSeekPreview(dragProgress.toInt())
                    change.consume()
                }
            }
        }

    Canvas(seekModifier) {
        val progress: Float = when {
            state.dragging && state.duration > 0 ->
                state.seekPreviewPositionMs.toFloat() / state.duration * SEEK_MAX
            state.duration > 0 -> state.position.toFloat() / state.duration * SEEK_MAX
            else -> 0f
        }
        val buffered: Float =
            if (state.duration > 0) state.bufferedPercent / 100f * SEEK_MAX else 0f
        val trackHeight = trackHeightDp.toPx()
        val centerY = size.height / 2
        val corner = CornerRadius(trackHeight / 2)
        drawRoundRect(
            color = Color(0x4DFFFFFF),
            topLeft = Offset(0f, centerY - trackHeight / 2),
            size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
            cornerRadius = corner,
        )
        if (buffered > 0f) {
            drawRoundRect(
                color = Color(0x66FFFFFF),
                topLeft = Offset(0f, centerY - trackHeight / 2),
                size = androidx.compose.ui.geometry.Size(size.width * (buffered / SEEK_MAX), trackHeight),
                cornerRadius = corner,
            )
        }
        if (progress > 0f) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.95f),
                topLeft = Offset(0f, centerY - trackHeight / 2),
                size = androidx.compose.ui.geometry.Size(size.width * (progress / SEEK_MAX), trackHeight),
                cornerRadius = corner,
            )
        }
        val thumbRadius = thumbRadiusPx
        val thumbCenter = Offset(size.width * (progress / SEEK_MAX), centerY)
        drawCircle(Color.White, radius = thumbRadius, center = thumbCenter)
        drawCircle(
            Color.White.copy(alpha = 0.55f),
            radius = thumbRadius,
            center = thumbCenter,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}
