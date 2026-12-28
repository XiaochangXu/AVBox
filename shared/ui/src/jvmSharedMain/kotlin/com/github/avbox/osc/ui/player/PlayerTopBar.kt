package com.github.avbox.osc.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.PlayerUiState
import com.github.avbox.osc.ui.platform.platformSmallestWidthDp
import com.github.avbox.osc.ui.platform.screenOrientationLandscape
import com.github.avbox.osc.ui.platform.screenWidthDp
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private val PreviewTopPadding = 4.dp

private val FullscreenTopPadding = 4.dp

private val TopBarSysInfoMinHeight = 16.dp

private val TopBarBatteryIconSize = 16.dp

private const val TopBarTextLineHeightRatio = 1.2f

@Composable
private fun topBarLineHeight(mm: Float) = playerTextSize(mm) * TopBarTextLineHeightRatio

val TopBarActionSize = 42.dp

val TopBarActionIconSize = 28.dp

@Composable
fun PlayerActionIcons(
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    size: Dp = playerDim(PlayerDims.VS_60),
    iconSize: Dp = playerDim(PlayerDims.VS_40),
    spread: Boolean = false,
    showCast: Boolean = true,
) {
    Row(
        modifier,
        horizontalArrangement = if (spread) Arrangement.Start else Arrangement.spacedBy(playerDim(PlayerDims.VS_8)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showCast) {
            PlayerActionIconButton(
                iconRes = Res.drawable.ic_detail_cast,
                contentDescription = stringResource(Res.string.common_cast),
                box = size,
                iconSize = iconSize,
                expand = spread,
                onClick = actions::onCastClicked,
            )
        }
        PlayerActionIconButton(
            iconRes = Res.drawable.player_ic_menu_subtitle,
            contentDescription = stringResource(Res.string.player_menu_subtitle),
            box = size,
            iconSize = iconSize,
            expand = spread,
            onClick = actions::onSubtitleClicked,
        )
        PlayerActionIconButton(
            iconRes = Res.drawable.player_ic_menu_danmu,
            contentDescription = stringResource(Res.string.player_menu_danmu),
            box = size,
            iconSize = iconSize,
            expand = spread,
            onClick = actions::onDanmuSettingClicked,
            onLongClick = actions::onDanmuSettingLongClicked,
        )
        PlayerActionIconButton(
            iconRes = Res.drawable.player_ic_menu_audio,
            contentDescription = stringResource(Res.string.player_menu_audio_track),
            box = size,
            iconSize = iconSize,
            expand = spread,
            onClick = actions::onAudioTrackClicked,
        )
        PlayerActionIconButton(
            iconRes = Res.drawable.player_ic_menu_video,
            contentDescription = stringResource(Res.string.player_menu_video_track),
            box = size,
            iconSize = iconSize,
            expand = spread,
            onClick = actions::onVideoTrackClicked,
        )
    }
}

@Composable
private fun RowScope.PlayerActionIconButton(
    iconRes: DrawableResource,
    contentDescription: String,
    box: Dp,
    iconSize: Dp,
    expand: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        (if (expand) Modifier.weight(1f).height(box) else Modifier.size(box))
            .playerPressEffect(onTap = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            modifier = Modifier.size(iconSize),
        )
    }
}

const val TOP_BAR_ROOT_TAG = "playerTopBarRoot"

const val TOP_BAR_BACK_TAG = "playerTopBarBack"

@Composable
fun PlayerTopBar(state: PlayerUiState, actions: PlayerActions, showCast: Boolean = true) {
    val showActionsInTopBar = screenOrientationLandscape()
    val rightVisible = state.topRightVisible && !state.previewMode
    val sysInfoVisible = rightVisible && !state.inlineMode
    val edge = playerEdgePadding()
    val topPad = if (state.previewMode) PreviewTopPadding else FullscreenTopPadding
    val titleLift = if (sysInfoVisible) playerDim(PlayerDims.VS_5) else 0.dp
    val batteryIconSize = if (platformSmallestWidthDp() >= 600) {
        playerDim(PlayerDims.VS_24)
    } else {
        TopBarBatteryIconSize
    }
    val density = LocalDensity.current
    val topInset = if (screenWidthDp() >= 600) {
        WindowInsets.displayCutout
    } else {
        WindowInsets.safeDrawing
    }
    val topInsetPx = topInset.getTop(density)
    var barTopPx by remember { mutableStateOf(Float.NaN) }
    val extraTop = if (barTopPx.isNaN()) {
        0.dp
    } else {
        with(density) { (topInsetPx - barTopPx).coerceIn(0f, topInsetPx.toFloat()).toDp() }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .testTag(TOP_BAR_ROOT_TAG)
            .onGloballyPositioned {
                barTopPx = it.positionInWindow().y
            }
    ) {
        Box {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(playerDim(PlayerDims.VS_140))
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.65f),
                                0.45f to Color.Black.copy(alpha = 0.28f),
                                1f to Color.Transparent,
                            )
                        )
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(
                            start = edge,
                            end = edge,
                            top = topPad + extraTop,
                            bottom = playerDim(PlayerDims.VS_5),
                        ),
                ) {
                    if (sysInfoVisible) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = TopBarSysInfoMinHeight),
                        ) {
                            Text(
                                text = state.sysTime,
                                color = Color.White,
                                fontSize = playerTextSize(PlayerDims.TS_18),
                                lineHeight = topBarLineHeight(PlayerDims.TS_18),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier.align(Alignment.Center),
                            )
                            Row(
                                modifier = Modifier.align(Alignment.CenterEnd),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (state.netType.isNotBlank()) {
                                    Text(
                                        text = state.netType,
                                        color = Color.White,
                                        fontSize = playerTextSize(PlayerDims.TS_18),
                                        lineHeight = topBarLineHeight(PlayerDims.TS_18),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        modifier = Modifier.padding(end = playerDim(PlayerDims.VS_8)),
                                    )
                                }
                                if (state.batteryPercent in 0..100) {
                                    Text(
                                        text = "${state.batteryPercent}%",
                                        color = Color.White,
                                        fontSize = playerTextSize(PlayerDims.TS_18),
                                        lineHeight = topBarLineHeight(PlayerDims.TS_18),
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                    Image(
                                        painter = painterResource(batteryIcon(state)),
                                        contentDescription = null,
                                        modifier = Modifier
                                            .padding(start = 4.dp)
                                            .size(batteryIconSize),
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .offset(y = -titleLift),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (state.topLeftVisible) {
                            Box(
                                Modifier
                                    .size(playerDim(PlayerDims.VS_50))
                                    .playerPressEffect(onTap = { actions.onBackClicked() }),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(Res.drawable.ic_arrow_left),
                                    contentDescription = stringResource(Res.string.common_back),
                                    modifier = Modifier
                                        .size(playerDim(PlayerDims.VS_40))
                                        .testTag(TOP_BAR_BACK_TAG),
                                )
                            }
                            val titleLine = when {
                                state.title.isBlank() -> state.episodeLabel
                                state.episodeLabel.isBlank() -> state.title
                                else -> state.title + " " + state.episodeLabel
                            }
                            Text(
                                text = titleLine,
                                color = Color.White,
                                fontSize = playerTextSize(PlayerDims.TS_26),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = playerDim(PlayerDims.VS_10)),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (rightVisible && showActionsInTopBar) {
                            PlayerActionIcons(actions = actions, showCast = showCast)
                        }
                    }
                    if (state.topLeftVisible) {
                        val sizeLine = if (state.videoQuality.isBlank()) {
                            state.videoSize
                        } else {
                            state.videoSize + " · " + state.videoQuality
                        }
                        if (sizeLine.isNotBlank()) {
                            Text(
                                text = sizeLine,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = playerTextSize(PlayerDims.TS_18),
                                lineHeight = topBarLineHeight(PlayerDims.TS_18),
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(
                                        start = playerDim(PlayerDims.VS_50) + playerDim(PlayerDims.VS_10),
                                        top = 2.dp,
                                    )
                                    .offset(y = -titleLift),
                            )
                        }
                    }
                }
            }
        }
}

private fun batteryIcon(state: PlayerUiState): DrawableResource = when {
    state.batteryCharging -> Res.drawable.ic_battery_charging
    state.batteryPercent <= 16 -> Res.drawable.ic_battery_1
    state.batteryPercent <= 33 -> Res.drawable.ic_battery_2
    state.batteryPercent <= 50 -> Res.drawable.ic_battery_3
    state.batteryPercent <= 66 -> Res.drawable.ic_battery_4
    state.batteryPercent <= 83 -> Res.drawable.ic_battery_5
    else -> Res.drawable.ic_battery_6
}
