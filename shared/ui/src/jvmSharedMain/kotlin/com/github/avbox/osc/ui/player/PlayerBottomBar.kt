package com.github.avbox.osc.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import kotlin.math.abs
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private const val SEEK_MAX = 1000

private val PreviewPlayPauseBox = 40.dp

private const val SEEK_TRACK_DIM = 6f

private const val SEEK_TRACK_ACTIVE_DIM = 12f

private const val SEEK_THUMB_DIM = 8f

private const val SEEK_THUMB_ACTIVE_DIM = 12f

private const val SEEK_PLAYBACK_TWEEN_MAX_MS = 2500

private val SeekProgressSpring = spring<Float>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
    visibilityThreshold = 0.0005f,
)

private class SeekMotionTracker(var lastTarget: Float) {
    var lastTimeMs: Long = System.currentTimeMillis()
    var avgStep: Float = 0f
    var handledTapTick: Int = 0
}

@Composable
fun PlayerBottomBar(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    showCast: Boolean = true,
    showTimeMarks: Boolean = false,
) {
    val edge = playerEdgePadding()
    val portraitActions = !screenOrientationLandscape()
    val bottomPad = if (state.previewMode) {
        (16.dp + playerDim(PlayerDims.VS_30) / 2 - PreviewPlayPauseBox / 2).coerceAtLeast(0.dp)
    } else {
        3.dp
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
                showTimeMarks = showTimeMarks && !portraitActions,
                modifier = Modifier.padding(top = 4.dp),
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
                            textColor = if (item.isDefault) PlayerAccentColor else Color.White,
                            textSizeMm = PlayerDims.TS_20,
                        )
                    }
                }
            }
        }
    }
}

const val OVERLAY_PILL_ALPHA = 0.2f

private val PlayerAccentColor = Color(0xFF02F8E1)

@Composable
private fun PlayerActionRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    showTimeMarks: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerTransportRow(
            state = state,
            actions = actions,
            modifier = Modifier.weight(1f),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_40)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showTimeMarks) {
                TimeMarkButton(
                    markedText = state.timeStartText,
                    labelRes = Res.string.player_time_start,
                    onClick = actions::onTimeStartClicked,
                    onLongClick = actions::onTimeStartLongClicked,
                )
                TimeMarkButton(
                    markedText = state.timeEndText,
                    labelRes = Res.string.player_time_end,
                    onClick = actions::onTimeEndClicked,
                    onLongClick = actions::onTimeEndLongClicked,
                )
            }
            PlayerBarTextButton(
                text = stringResource(Res.string.detail_episodes),
                onClick = actions::onEpisodeClicked,
            )
            PlayerBarTextButton(
                text = stringResource(Res.string.player_menu_more),
                onClick = actions::onParamsClicked,
            )
        }
    }
}

@Composable
private fun TimeMarkButton(
    markedText: String,
    labelRes: StringResource,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val label = stringResource(labelRes)
    PlayerBarTextButton(
        text = if (markedText.isEmpty()) label else "$label $markedText",
        onClick = onClick,
        onLongClick = onLongClick,
    )
}

@Composable
private fun PlayerBarTextButton(
    text: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Text(
        text = text,
        color = Color.White,
        fontSize = playerTextSize(PlayerDims.TS_24),
        fontWeight = FontWeight.Medium,
        maxLines = 1,
        modifier = Modifier
            .playerPressEffect(onTap = onClick, onLongClick = onLongClick)
            .padding(vertical = playerDim(PlayerDims.VS_15), horizontal = playerDim(PlayerDims.VS_5)),
    )
}

private const val TRANSPORT_COUNT = 3

// play 图形左留白 320/960、pause 240/960，取中值让两态各偏约 2 单位且切换零位移
private const val PLAY_PAUSE_GLYPH_LEFT_RATIO = (1f / 3f + 0.25f) / 2f

const val TRANSPORT_PLAY_PAUSE_TAG = "playerTransportPlayPause"

@Composable
private fun PlayerTransportRow(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val gap = playerDim(PlayerDims.VS_12)
    val preferred = playerDim(PlayerDims.VS_60)
    BoxWithConstraints(modifier) {
        val box = minOf(preferred, (maxWidth - gap * (TRANSPORT_COUNT - 1)) / TRANSPORT_COUNT)
            .coerceAtLeast(1.dp)
        val sideIcon = minOf(playerDim(PlayerDims.VS_50), box)
        val playing = state.playbackActive
        val leadingInset = (box - sideIcon) / 2 + sideIcon * PLAY_PAUSE_GLYPH_LEFT_RATIO
        Row(
            modifier = Modifier.offset(x = -leadingInset),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TransportButton(
                iconRes = if (playing) Res.drawable.player_ic_pause else Res.drawable.player_ic_play,
                contentDescription = stringResource(if (playing) Res.string.common_pause else Res.string.common_play),
                box = box,
                iconSize = sideIcon,
                testTag = TRANSPORT_PLAY_PAUSE_TAG,
                onClick = actions::onPlayPauseClicked,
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
        Modifier
            .size(box)
            .playerPressEffect(onTap = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier
                .size(iconSize)
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
    }
}

@Composable
private fun PlayerInfoPill(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.padding(vertical = playerDim(PlayerDims.VS_5)),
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
        modifier = Modifier
            .size(PreviewPlayPauseBox)
            .playerPressEffect(onTap = actions::onPlayPauseClicked),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(
                if (playing) Res.drawable.player_ic_pause else Res.drawable.player_ic_play
            ),
            contentDescription = stringResource(if (playing) Res.string.common_pause else Res.string.common_play),
            colorFilter = ColorFilter.tint(Color.White.copy(alpha = 0.9f)),
            modifier = Modifier.size(22.dp),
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
    var tapSeekTick by remember { mutableIntStateOf(0) }

    val seekActive = draggingLocal || state.dragging
    val trackHeightDp = playerDim(SEEK_TRACK_DIM)
    val trackActiveHeightDp = playerDim(SEEK_TRACK_ACTIVE_DIM)
    val trackHeightAnim = animateFloatAsState(
        targetValue = if (seekActive) trackActiveHeightDp.value else trackHeightDp.value,
        animationSpec = motionFastSpatialSpec<Float>(),
        label = "seekTrackHeight",
    )
    val thumbNormalDp = playerDim(SEEK_THUMB_DIM)
    val thumbActiveDp = playerDim(SEEK_THUMB_ACTIVE_DIM)
    val thumbRadiusDp = animateFloatAsState(
        targetValue = if (seekActive) thumbActiveDp.value else thumbNormalDp.value,
        animationSpec = motionFastSpatialSpec<Float>(),
        label = "seekThumbRadius",
    )

    val targetFraction = when {
        state.duration <= 0 -> 0f
        draggingLocal -> (dragProgress / SEEK_MAX.toFloat()).coerceIn(0f, 1f)
        state.dragging -> (state.seekPreviewPositionMs.toFloat() / state.duration).coerceIn(0f, 1f)
        else -> (state.position.toFloat() / state.duration).coerceIn(0f, 1f)
    }
    val progressAnim = remember { Animatable(targetFraction) }
    val tracker = remember { SeekMotionTracker(targetFraction) }

    LaunchedEffect(targetFraction, state.duration, draggingLocal, state.dragging, tapSeekTick) {
        val isTapSeek = tracker.handledTapTick != tapSeekTick
        tracker.handledTapTick = tapSeekTick
        when {
            state.duration <= 0 || draggingLocal || isTapSeek -> {
                progressAnim.snapTo(targetFraction)
                tracker.lastTimeMs = System.currentTimeMillis()
                tracker.lastTarget = targetFraction
            }
            state.dragging -> {
                progressAnim.animateTo(targetFraction, SeekProgressSpring)
                tracker.lastTimeMs = System.currentTimeMillis()
                tracker.lastTarget = targetFraction
            }
            else -> {
                val now = System.currentTimeMillis()
                val intervalMs = now - tracker.lastTimeMs
                tracker.lastTimeMs = now
                val prevTarget = tracker.lastTarget
                val step = abs(targetFraction - prevTarget)
                tracker.lastTarget = targetFraction
                val remaining = abs(progressAnim.value - prevTarget)
                val avgStep = tracker.avgStep
                val isSteadyTick = intervalMs in 100L..SEEK_PLAYBACK_TWEEN_MAX_MS.toLong() &&
                    remaining <= maxOf(step, 0.002f) &&
                    (if (avgStep > 0f) step <= avgStep * 3f else step <= 3000f / state.duration)
                if (isSteadyTick) {
                    tracker.avgStep = if (avgStep > 0f) avgStep * 0.6f + step * 0.4f else step
                    progressAnim.animateTo(
                        targetFraction,
                        tween(
                            durationMillis = intervalMs.toInt().coerceIn(120, SEEK_PLAYBACK_TWEEN_MAX_MS),
                            easing = LinearEasing,
                        ),
                    )
                } else {
                    if (step > 0f && avgStep <= 0f) tracker.avgStep = step
                    progressAnim.animateTo(targetFraction, SeekProgressSpring)
                }
            }
        }
    }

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
                tapSeekTick++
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
        val fraction = progressAnim.value.coerceIn(0f, 1f)
        val bufferedFraction =
            if (state.duration > 0) (state.bufferedPercent / 100f).coerceIn(0f, 1f) else 0f
        val trackHeight = trackHeightAnim.value.dp.toPx()
        val centerY = size.height / 2
        val corner = CornerRadius(trackHeight / 2)
        drawRoundRect(
            color = Color(0x4DFFFFFF),
            topLeft = Offset(0f, centerY - trackHeight / 2),
            size = androidx.compose.ui.geometry.Size(size.width, trackHeight),
            cornerRadius = corner,
        )
        if (bufferedFraction > 0f) {
            drawRoundRect(
                color = Color(0x66FFFFFF),
                topLeft = Offset(0f, centerY - trackHeight / 2),
                size = androidx.compose.ui.geometry.Size(size.width * bufferedFraction, trackHeight),
                cornerRadius = corner,
            )
        }
        if (fraction > 0f) {
            drawRoundRect(
                color = Color.White.copy(alpha = 0.95f),
                topLeft = Offset(0f, centerY - trackHeight / 2),
                size = androidx.compose.ui.geometry.Size(size.width * fraction, trackHeight),
                cornerRadius = corner,
            )
        }
        val thumbRadius = thumbRadiusDp.value.dp.toPx()
        val thumbCenter = Offset(size.width * fraction, centerY)
        drawCircle(Color.White, radius = thumbRadius, center = thumbCenter)
        drawCircle(
            Color.White.copy(alpha = 0.55f),
            radius = thumbRadius,
            center = thumbCenter,
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}
