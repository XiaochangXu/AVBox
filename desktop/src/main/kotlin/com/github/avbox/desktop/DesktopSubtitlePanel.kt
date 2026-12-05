package com.github.avbox.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.github.avbox.osc.bean.SourceSubtitle
import com.github.avbox.osc.ui.player.PlayerDialog
import com.github.avbox.osc.ui.player.PlayerDims
import com.github.avbox.osc.ui.player.SheetButton
import com.github.avbox.osc.ui.player.SheetHeaderRow
import com.github.avbox.osc.ui.player.SheetInput
import com.github.avbox.osc.ui.player.SheetLoading
import com.github.avbox.osc.ui.player.SheetPanel
import com.github.avbox.osc.ui.player.SheetTextAction
import com.github.avbox.osc.ui.player.playerDim
import com.github.avbox.osc.ui.player.playerTextSize

@Composable
internal fun DesktopSubtitlePanel(
    panel: DesktopSubtitlePanelState,
    onClose: () -> Unit,
    onSearch: (String) -> Unit,
    onOpenRelease: (SourceSubtitle) -> Unit,
    onPick: (SourceSubtitle) -> Unit,
    onBack: () -> Unit,
) {
    var input by remember { mutableStateOf(panel.word) }
    LaunchedEffect(panel.word) { input = panel.word }
    PlayerDialog(onDismiss = onClose) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val panelWidth = maxWidth * 0.86f
            val panelHeight = maxHeight * 0.84f
            SheetPanel(width = panelWidth, modifier = Modifier.height(panelHeight)) {
                Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
                SheetHeaderRow(
                    title = if (panel.inFiles) panel.release?.name.orEmpty() else "在线字幕",
                    action = {
                        if (panel.inFiles) {
                            SheetTextAction(text = "返回", onClick = onBack)
                        } else {
                            SheetTextAction(text = "关闭", onClick = onClose)
                        }
                    },
                )
                Spacer(Modifier.height(playerDim(PlayerDims.VS_10)))
                if (!panel.inFiles) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = playerDim(PlayerDims.VS_30))
                            .height(playerDim(PlayerDims.VS_50)),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SheetInput(
                            value = input,
                            onValueChange = { input = it },
                            hint = "输入影片名",
                            modifier = Modifier.weight(1f),
                            onSubmit = { onSearch(input) },
                        )
                        Spacer(Modifier.width(playerDim(PlayerDims.VS_8)))
                        SheetButton(text = "搜索", onClick = { onSearch(input) })
                    }
                    Spacer(Modifier.height(playerDim(PlayerDims.VS_10)))
                }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = playerDim(PlayerDims.VS_30)),
                ) {
                    when {
                        panel.loading -> SheetLoading(size = playerDim(PlayerDims.VS_50))

                        panel.items.isEmpty() -> Text(
                            text = panel.error.ifEmpty { "暂无字幕" },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = playerTextSize(PlayerDims.TS_20),
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.Center),
                        )

                        else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(playerDim(PlayerDims.VS_5))) {
                            itemsIndexed(panel.items) { _, item ->
                                SheetButton(
                                    text = subtitleLabel(item),
                                    onClick = {
                                        if (panel.inFiles) onPick(item) else onOpenRelease(item)
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(playerDim(PlayerDims.VS_20)))
            }
        }
    }
}

private fun subtitleLabel(item: SourceSubtitle): String {
    val name = item.name.orEmpty().ifEmpty { item.url.orEmpty() }
    return if (item.isZip) "$name（压缩包）" else name
}
