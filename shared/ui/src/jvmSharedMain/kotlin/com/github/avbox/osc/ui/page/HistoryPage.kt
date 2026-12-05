package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.osc.util.VodKeys
import com.github.avbox.shared.ui.resources.*
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private data class HistoryContent(
    val items: List<VodInfo>,
    val episodeTotals: Map<String, Int>,
    val playedPercents: Map<String, Int>,
)

fun historyKey(item: VodInfo): String = item.sourceKey + "|" + item.id

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryTab(
    items: List<VodInfo>,
    loading: Boolean,
    episodeTotals: Map<String, Int>,
    playedPercents: Map<String, Int>,
    incognito: Boolean,
    placementAnim: Boolean,
    listState: LazyGridState,
    editMode: Boolean,
    selected: Set<String>,
    onToggleSelected: (String) -> Unit,
    onRequestDelete: (VodInfo) -> Unit,
    onOpenItem: (VodInfo) -> Unit,
    navStart: Dp,
    navBottom: Dp,
) {
    val nowMsState = rememberMinuteTickState()
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<IntOffset>()

    when {
        incognito -> Box(modifier = Modifier.fillMaxSize())

        loading -> Box(modifier = Modifier.fillMaxSize())

        else -> AnimatedContent(
            targetState = HistoryContent(items, episodeTotals, playedPercents),
            contentKey = { it.items.isEmpty() },
            transitionSpec = {
                fadeIn(animationSpec = effectsSpec) togetherWith
                    fadeOut(animationSpec = effectsSpec)
            },
            label = "historyContent",
        ) { content ->
            val itemKeys = remember(content.items) { content.items.uniqueLazyKeys(::historyKey) }
            if (content.items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = WindowSize.rowColumns((maxWidth - 32.dp - navStart).value.toInt(), 3)
                    LazyVerticalGrid(
                        state = listState,
                        columns = GridCells.Fixed(columns),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp + navStart,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 8.dp + navBottom,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        itemsIndexed(content.items, key = { index, _ -> itemKeys.getOrElse(index) { "__idx_$index" } }) { _, item ->
                            val itemKey = historyKey(item)
                            HistoryRow(
                                item = item,
                                totalEpisodes = content.episodeTotals[
                                    VodKeys.of(item.sourceKey, item.id),
                                ],
                                playedPercent = content.playedPercents[
                                    VodKeys.of(item.sourceKey, item.id),
                                ],
                                nowMs = nowMsState,
                                editMode = editMode,
                                selected = itemKey in selected,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = effectsSpec,
                                    placementSpec = if (placementAnim) spatialSpec else null,
                                    fadeOutSpec = effectsSpec,
                                ),
                                onClick = {
                                    if (editMode) {
                                        onToggleSelected(itemKey)
                                    } else {
                                        onOpenItem(item)
                                    }
                                },
                                onLongClick = {
                                    if (editMode) onToggleSelected(itemKey) else onRequestDelete(item)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberMinuteTickState(): State<Long> {
    val nowMs = remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(MINUTE_MS - System.currentTimeMillis() % MINUTE_MS)
            nowMs.value = System.currentTimeMillis()
        }
    }
    return nowMs
}

private const val MINUTE_MS = 60_000L
