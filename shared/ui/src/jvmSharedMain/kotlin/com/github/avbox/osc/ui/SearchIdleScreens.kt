@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.SettingsIconBadge
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.page.ManageActionIcon
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun SearchIdleContent(
    history: List<String>,
    hotSearch: List<String>,
    suggest: List<String>,
    query: String,
    topPad: Dp,
    incognito: Boolean,
    onSearch: (String) -> Unit,
    onClearHistory: () -> Unit,
    onRemoveHistory: (String) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val effectsSpec = motionEffectsSpec<Float>()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .clearFocusOnDrag(focusManager),
    ) {
        Spacer(Modifier.height(topPad - 20.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 32.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.cardContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsIconBadge(Res.drawable.ic_search_history, stringResource(Res.string.search_history))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(Res.string.search_history),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                ManageActionIcon(
                    iconRes = Res.drawable.ic_delete,
                    contentDescription = stringResource(Res.string.search_history_clear),
                    onClick = onClearHistory,
                )
            }
            if (incognito) {
                Text(
                    text = stringResource(Res.string.search_incognito),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            } else {
                AnimatedContent(
                    targetState = history,
                    contentKey = { it.isEmpty() },
                    transitionSpec = {
                        (
                            fadeIn(animationSpec = effectsSpec) togetherWith
                                fadeOut(animationSpec = effectsSpec)
                            ).using(SizeTransform(clip = false))
                    },
                    label = "searchHistory",
                ) { list ->
                    if (list.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.search_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            list.forEach { word ->
                                HistoryChip(
                                    word = word,
                                    onClick = { onSearch(word) },
                                    onLongClick = { onRemoveHistory(word) },
                                )
                            }
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.cardContainer)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            val suggestTitle = if (query.isBlank()) {
                stringResource(Res.string.search_hot_rank)
            } else {
                stringResource(Res.string.search_suggest)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsIconBadge(Res.drawable.ic_hot_search, suggestTitle)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = suggestTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            AnimatedContent(
                targetState = suggest,
                contentKey = { it.isEmpty() },
                transitionSpec = {
                    (
                        fadeIn(animationSpec = effectsSpec) togetherWith
                            fadeOut(animationSpec = effectsSpec)
                        ).using(SizeTransform(clip = false))
                },
                label = "searchSuggest",
            ) { list ->
                if (list.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        list.forEach { word ->
                            HistoryChip(word = word, onClick = { onSearch(word) }, onLongClick = {})
                        }
                    }
                } else if (hotSearch.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.search_hot_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    )
                } else {
                    Column(modifier = Modifier.padding(top = 8.dp)) {
                        hotSearch.chunked(2).forEachIndexed { rowIdx, pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                pair.forEachIndexed { colIdx, title ->
                                    val rank = rowIdx * 2 + colIdx + 1
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onSearch(title) }
                                            .padding(vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = rank.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (rank <= 3) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.width(20.dp),
                                        )
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(start = 10.dp),
                                        )
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
