package com.github.avbox.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.github.avbox.osc.ui.player.LocalPlayerSheetDismiss
import com.github.avbox.osc.ui.player.PlayerDialog
import com.github.avbox.osc.ui.player.PlayerDims
import com.github.avbox.osc.ui.player.SheetButton
import com.github.avbox.osc.ui.player.SheetPanel
import com.github.avbox.osc.ui.player.SheetTextAction
import com.github.avbox.osc.ui.player.playerDim
import com.github.avbox.osc.ui.player.playerTextSize
import java.util.Locale

@Composable
internal fun DesktopSubtitleSheet(
    internalCount: Int,
    onClose: () -> Unit,
    onDismissReady: (() -> Unit) -> Unit,
    onSelectInternal: () -> Unit,
    onSelectLocal: () -> Unit,
    onSelectRemote: () -> Unit,
    onApplyStyle: () -> Unit,
) {
    var size by remember { mutableIntStateOf(DesktopSubtitleSettings.size()) }
    var pos by remember { mutableIntStateOf(DesktopSubtitleSettings.pos()) }
    var delay by remember { mutableIntStateOf(DesktopSubtitleSettings.delayMs()) }
    var style by remember { mutableIntStateOf(DesktopSubtitleSettings.style()) }

    PlayerDialog(onDismiss = onClose) {
        val dismiss = LocalPlayerSheetDismiss.current
        SideEffect { onDismissReady(dismiss) }
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val panelWidth = minOf(maxWidth * 0.72f, playerDim(PlayerDims.VS_640))
            SheetPanel(
                width = panelWidth,
                modifier = Modifier.heightIn(max = maxHeight * 0.92f),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Column(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(playerDim(PlayerDims.VS_480))
                            .padding(vertical = playerDim(PlayerDims.VS_30)),
                        verticalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_10)),
                    ) {
                        if (internalCount > 0) {
                            SheetButton(
                                text = "选择内置字幕",
                                onClick = onSelectInternal,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        SheetButton(
                            text = "选择本地字幕",
                            onClick = onSelectLocal,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SheetButton(
                            text = "在线搜索字幕",
                            onClick = onSelectRemote,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(playerDim(PlayerDims.VS_60)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SheetButton(
                                text = "字号减小",
                                onClick = {
                                    size = (size - DesktopSubtitleSettings.SIZE_STEP)
                                        .coerceAtLeast(DesktopSubtitleSettings.SIZE_MIN)
                                    DesktopSubtitleSettings.setSize(size)
                                    onApplyStyle()
                                },
                                modifier = Modifier.width(playerDim(PlayerDims.VS_140)),
                            )
                            ValueText(size.toString())
                            SheetButton(
                                text = "字号增大",
                                onClick = {
                                    size = (size + DesktopSubtitleSettings.SIZE_STEP)
                                        .coerceAtMost(DesktopSubtitleSettings.SIZE_MAX)
                                    DesktopSubtitleSettings.setSize(size)
                                    onApplyStyle()
                                },
                                modifier = Modifier.width(playerDim(PlayerDims.VS_140)),
                            )
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(playerDim(PlayerDims.VS_60)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SheetButton(
                                text = "字幕上移",
                                onClick = {
                                    pos = (pos - DesktopSubtitleSettings.POS_STEP)
                                        .coerceAtLeast(DesktopSubtitleSettings.POS_MIN)
                                    DesktopSubtitleSettings.setPos(pos)
                                    onApplyStyle()
                                },
                                modifier = Modifier.width(playerDim(PlayerDims.VS_140)),
                            )
                            SheetTextAction(
                                text = "重置",
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = playerDim(PlayerDims.VS_10)),
                                onClick = {
                                    DesktopSubtitleSettings.reset()
                                    size = DesktopSubtitleSettings.size()
                                    pos = DesktopSubtitleSettings.pos()
                                    delay = DesktopSubtitleSettings.delayMs()
                                    style = DesktopSubtitleSettings.style()
                                    onApplyStyle()
                                },
                            )
                            SheetButton(
                                text = "字幕下移",
                                onClick = {
                                    pos = (pos + DesktopSubtitleSettings.POS_STEP)
                                        .coerceAtMost(DesktopSubtitleSettings.POS_MAX)
                                    DesktopSubtitleSettings.setPos(pos)
                                    onApplyStyle()
                                },
                                modifier = Modifier.width(playerDim(PlayerDims.VS_140)),
                            )
                        }
                        Text(
                            text = "当前位置 $pos",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = playerTextSize(PlayerDims.TS_20),
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(playerDim(PlayerDims.VS_60)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SheetButton(
                                text = "白色",
                                onClick = {
                                    style = DesktopSubtitleSettings.STYLE_DEFAULT
                                    DesktopSubtitleSettings.setStyle(style)
                                    onApplyStyle()
                                },
                                selected = style == DesktopSubtitleSettings.STYLE_DEFAULT,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(playerDim(PlayerDims.VS_10)))
                            SheetButton(
                                text = "粉色",
                                onClick = {
                                    style = DesktopSubtitleSettings.STYLE_PINK
                                    DesktopSubtitleSettings.setStyle(style)
                                    onApplyStyle()
                                },
                                selected = style == DesktopSubtitleSettings.STYLE_PINK,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            text = "字幕延迟（秒）",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = playerTextSize(PlayerDims.TS_20),
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .height(playerDim(PlayerDims.VS_60)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SheetButton(
                                text = "字幕提前",
                                onClick = {
                                    delay -= DesktopSubtitleSettings.DELAY_STEP_MS
                                    DesktopSubtitleSettings.setDelayMs(delay)
                                    onApplyStyle()
                                },
                                modifier = Modifier.width(playerDim(PlayerDims.VS_140)),
                            )
                            ValueText(formatDelay(delay))
                            SheetButton(
                                text = "字幕推迟",
                                onClick = {
                                    delay += DesktopSubtitleSettings.DELAY_STEP_MS
                                    DesktopSubtitleSettings.setDelayMs(delay)
                                    onApplyStyle()
                                },
                                modifier = Modifier.width(playerDim(PlayerDims.VS_140)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ValueText(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = playerTextSize(PlayerDims.TS_26),
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .weight(1f)
            .padding(horizontal = playerDim(PlayerDims.VS_10)),
    )
}

private fun formatDelay(delayMs: Int): String {
    if (delayMs == 0) return "0"
    return String.format(Locale.US, "%.1f", delayMs / 1000.0)
}
