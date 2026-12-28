@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.github.avbox.osc.ui.page

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSelectableChip
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.couiSettingsPageColors
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.layout.CouiPageDefaults
import com.itos.coui.shape.CouiCapsuleShape
import com.itos.coui.text.CouiTextKind
import com.itos.coui.text.Text as CouiText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun CouiSearchIdleContent(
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
    val colors = couiSettingsPageColors()
    val focusManager = LocalFocusManager.current
    val effectsSpec = motionEffectsSpec<Float>()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .clearFocusOnDrag(focusManager),
    ) {
        Spacer(Modifier.height(topPad + CouiPageDefaults.groupSpacing))
        CouiSearchSectionHeader(
            title = stringResource(Res.string.search_history),
            actionIconRes = Res.drawable.ic_delete,
            actionDescription = stringResource(Res.string.search_history_clear),
            onAction = onClearHistory,
        )
        if (incognito) {
            CouiSearchHint(stringResource(Res.string.search_incognito))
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
                label = "couiSearchHistory",
            ) { list ->
                if (list.isEmpty()) {
                    CouiSearchHint(stringResource(Res.string.search_history_empty))
                } else {
                    CouiSearchChips(
                        words = list,
                        onSearch = onSearch,
                        onRemove = onRemoveHistory,
                    )
                }
            }
        }
        Spacer(Modifier.height(24.dp))
        CouiSearchSectionHeader(
            title = if (query.isBlank()) {
                stringResource(Res.string.search_hot_rank)
            } else {
                stringResource(Res.string.search_suggest)
            },
        )
        AnimatedContent(
            targetState = suggest,
            contentKey = { it.isEmpty() },
            transitionSpec = {
                (
                    fadeIn(animationSpec = effectsSpec) togetherWith
                        fadeOut(animationSpec = effectsSpec)
                    ).using(SizeTransform(clip = false))
            },
            label = "couiSearchSuggest",
        ) { list ->
            when {
                list.isNotEmpty() -> CouiSearchChips(words = list, onSearch = onSearch)
                hotSearch.isEmpty() -> CouiSearchHint(stringResource(Res.string.search_hot_empty))
                else -> CouiSearchHotList(titles = hotSearch, onSearch = onSearch)
            }
        }
        Spacer(Modifier.height(CouiPageDefaults.groupSpacing))
    }
}

@Composable
private fun CouiSearchSectionHeader(
    title: String,
    actionIconRes: DrawableResource? = null,
    actionDescription: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = couiSettingsPageColors()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = CouiPageDefaults.horizontalMargin, end = 8.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CouiText(
            text = title,
            kind = CouiTextKind.ItemTitle,
            color = colors.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionIconRes != null && onAction != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAction),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(actionIconRes),
                    contentDescription = actionDescription,
                    tint = colors.summary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun CouiSearchChips(
    words: List<String>,
    onSearch: (String) -> Unit,
    onRemove: ((String) -> Unit)? = null,
) {
    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        words.forEach { word ->
            CouiSelectableChip(
                text = word,
                selected = false,
                shape = CouiCapsuleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                onClick = { onSearch(word) },
                onLongClick = onRemove?.let { remove -> { remove(word) } },
            )
        }
    }
}

@Composable
private fun CouiSearchHotList(
    titles: List<String>,
    onSearch: (String) -> Unit,
) {
    val colors = couiSettingsPageColors()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        titles.chunked(2).forEachIndexed { rowIndex, pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                pair.forEachIndexed { columnIndex, title ->
                    val rank = rowIndex * 2 + columnIndex + 1
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CouiCapsuleShape)
                            .clickable { onSearch(title) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CouiText(
                            text = rank.toString(),
                            kind = CouiTextKind.ItemSummary,
                            color = if (rank <= 3) colors.accent else colors.summary,
                            modifier = Modifier.width(22.dp),
                        )
                        CouiText(
                            text = title,
                            kind = CouiTextKind.ItemTitle,
                            color = colors.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                        )
                    }
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CouiSearchHint(text: String) {
    val colors = couiSettingsPageColors()
    CouiText(
        text = text,
        kind = CouiTextKind.ItemSummary,
        color = colors.summary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CouiPageDefaults.horizontalMargin, vertical = 12.dp),
    )
}
