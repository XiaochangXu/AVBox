package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.components.LoadState
import com.github.avbox.osc.ui.components.LoadStateBox
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.platform.PlatformLoadingIndicator
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectTab(
    items: List<CollectRowModel>,
    loading: Boolean,
    placementAnim: Boolean,
    unavailableKeys: Set<String>,
    columns: Int,
    listState: LazyGridState,
    editMode: Boolean,
    selected: Set<Int>,
    onToggleSelected: (Int) -> Unit,
    onRequestDelete: (CollectRowModel) -> Unit,
    onOpenItem: (CollectRowModel) -> Unit,
    navStart: Dp,
    navBottom: Dp,
) {
    val effectsSpec = motionEffectsSpec<Float>()
    val spatialSpec = motionSpatialSpec<IntOffset>()
    when {
        loading -> Box(modifier = Modifier.fillMaxSize())

        else -> AnimatedContent(
            targetState = items,
            contentKey = { it.isEmpty() },
            transitionSpec = {
                fadeIn(animationSpec = effectsSpec) togetherWith
                    fadeOut(animationSpec = effectsSpec)
            },
            label = "collectContent",
        ) { list ->
            val itemKeys = remember(list) { list.uniqueLazyKeys { it.id.toString() } }
            if (list.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val gridColumns = WindowSize.gridColumns(
                        availableWidthDp = (maxWidth - 32.dp - navStart).value.toInt(),
                        minColumns = columns,
                    )
                    LazyVerticalGrid(
                        state = listState,
                        columns = GridCells.Fixed(gridColumns),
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
                        itemsIndexed(list, key = { index, _ -> itemKeys.getOrElse(index) { "__idx_$index" } }) { _, item ->
                            CollectCard(
                                item = item,
                                unavailable = item.sourceKey?.let { unavailableKeys.contains(it) } == true,
                                editMode = editMode,
                                selected = item.id in selected,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = effectsSpec,
                                    placementSpec = if (placementAnim) spatialSpec else null,
                                    fadeOutSpec = effectsSpec,
                                ),
                                onClick = {
                                    if (editMode) {
                                        onToggleSelected(item.id)
                                    } else {
                                        onOpenItem(item)
                                    }
                                },
                                onLongClick = {
                                    if (editMode) onToggleSelected(item.id) else onRequestDelete(item)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectCard(
    item: CollectRowModel,
    unavailable: Boolean,
    editMode: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        ) {
            VodPoster(name = item.name, pic = item.pic, sourceKey = item.sourceKey, tmdbCacheOnly = true, modifier = Modifier.fillMaxSize())
            if (editMode) {
                SelectCircle(
                    selected = selected,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp),
                )
            }
            if (unavailable) {
                Text(
                    text = stringResource(Res.string.source_unavailable),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.error.copy(alpha = 0.85f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
        Text(
            text = item.name ?: "",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
    }
}
