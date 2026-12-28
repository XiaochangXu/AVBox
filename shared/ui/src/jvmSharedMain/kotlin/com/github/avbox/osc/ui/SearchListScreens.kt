package com.github.avbox.osc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.isDesktopPlatform
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.ui.components.PosterShape
import com.github.avbox.osc.ui.components.VodCard
import com.github.avbox.osc.ui.components.VodCardStyle
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.mouseDragScroll
import com.github.avbox.osc.ui.page.SearchSourceResult
import com.github.avbox.osc.ui.platform.PlatformLinearProgress
import com.github.avbox.osc.ui.theme.filterChipColors
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun SearchListResults(
    done: List<SearchSourceResult>,
    running: Boolean,
    selectedSource: String?,
    onSelectSource: (String?) -> Unit,
    listState: LazyListState,
    topPad: Dp,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    onOpenAll: (List<Movie.Video>, String) -> Unit,
    chip: (@Composable (name: String, selected: Boolean, onClick: () -> Unit) -> Unit)? = null,
    sourceHeader: (@Composable (name: String, onOpenAll: () -> Unit) -> Unit)? = null,
    card: (@Composable (video: Movie.Video, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) -> Unit)? = null,
    shapeFor: ((String?) -> PosterShape)? = null,
) {
    val focusManager = LocalFocusManager.current
    val outerPadding = if (isDesktopPlatform()) 24.dp else 16.dp
    val shown = if (selectedSource == null) done else done.filter { it.sourceKey == selectedSource }
    val shownKeys = remember(shown) { shown.uniqueLazyKeys { it.sourceKey.orEmpty() } }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .clearFocusOnDrag(focusManager),
        contentPadding = PaddingValues(top = topPad - 4.dp, bottom = 12.dp),
    ) {
        if (running || done.size > 1) {
            item(key = "search_leading") {
                Column {
                    val chipRowState = rememberLazyListState()
                    if (running) {
                        PlatformLinearProgress(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = outerPadding, vertical = 12.dp),
                        )
                    }
                    if (done.size > 1) {
                        val chipKeys = remember(done) { done.uniqueLazyKeys { it.sourceKey.orEmpty() } }
                        LazyRow(
                            modifier = Modifier
                                .padding(top = if (running) 0.dp else 12.dp)
                                .mouseDragScroll(chipRowState),
                            state = chipRowState,
                            contentPadding = PaddingValues(horizontal = outerPadding),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "filter_all") {
                                val name = stringResource(Res.string.common_all)
                                if (chip == null) {
                                    FilterChip(
                                        selected = selectedSource == null,
                                        onClick = { onSelectSource(null) },
                                        label = { Text(name) },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = MaterialTheme.colorScheme.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceBright,
                                        ),
                                        border = null,
                                    )
                                } else {
                                    chip(name, selectedSource == null, { onSelectSource(null) })
                                }
                            }
                            itemsIndexed(done, key = { index, _ -> chipKeys.getOrElse(index) { "__idx_$index" } }) { _, result ->
                                val selected = selectedSource == result.sourceKey
                                val onClick = {
                                    onSelectSource(
                                        if (selectedSource == result.sourceKey) null else result.sourceKey,
                                    )
                                }
                                if (chip == null) {
                                    FilterChip(
                                        selected = selected,
                                        onClick = onClick,
                                        label = { Text(result.sourceName) },
                                        shape = RoundedCornerShape(20.dp),
                                        colors = MaterialTheme.colorScheme.filterChipColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceBright,
                                        ),
                                        border = null,
                                    )
                                } else {
                                    chip(result.sourceName, selected, onClick)
                                }
                            }
                        }
                    }
                }
            }
        }
        itemsIndexed(shown, key = { index, _ -> shownKeys.getOrElse(index) { "__idx_$index" } }) { index, result ->
            Column(modifier = Modifier.padding(top = if (index == 0) 12.dp else 24.dp)) {
                if (sourceHeader == null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = outerPadding, end = outerPadding - 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = result.sourceName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            modifier = Modifier
                                .clickable {
                                    onOpenAll(result.videos, result.sourceName)
                                }
                                .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.common_all),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                } else {
                    sourceHeader(result.sourceName) { onOpenAll(result.videos, result.sourceName) }
                }
                val rowState = rememberLazyListState()
                val videoKeys = remember(result.videos) { result.videos.uniqueLazyKeys { it.id.orEmpty() } }
                val shape = shapeFor?.invoke(result.sourceKey) ?: PosterShape.Portrait
                val cardWidth = WindowSize.railCardWidth(shape == PosterShape.Landscape).dp
                LazyRow(
                    state = rowState,
                    modifier = Modifier.mouseDragScroll(rowState),
                    contentPadding = PaddingValues(horizontal = outerPadding),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        result.videos,
                        key = { index, _ -> videoKeys.getOrElse(index) { "__idx_$index" } },
                    ) { _, video ->
                        if (card == null) {
                            VodCard(
                                video = video,
                                onClick = { onCardClick(video) },
                                onLongClick = { onCardLongClick(video) },
                                modifier = Modifier.width(cardWidth),
                                style = VodCardStyle.Stacked,
                                shape = shape,
                            )
                        } else {
                            card(
                                video,
                                { onCardClick(video) },
                                { onCardLongClick(video) },
                                Modifier.width(cardWidth),
                            )
                        }
                    }
                }
            }
        }
    }
}
