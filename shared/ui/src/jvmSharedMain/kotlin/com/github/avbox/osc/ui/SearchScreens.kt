@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.github.avbox.osc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.platform.isDesktopPlatform
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.util.SearchLayout
import com.github.avbox.osc.ui.components.ClearFocusOnImeDismiss
import com.github.avbox.osc.ui.components.HoistedBasicTextField
import com.github.avbox.osc.ui.components.PressableCard
import com.github.avbox.osc.ui.components.VodPoster
import com.github.avbox.osc.ui.components.clearFocusOnDrag
import com.github.avbox.osc.ui.components.motionEffectsSpec
import com.github.avbox.osc.ui.components.motionSpatialSpec
import com.github.avbox.osc.ui.WindowSize
import com.github.avbox.osc.ui.page.SearchSourceResult
import com.github.avbox.osc.ui.platform.PlatformLinearProgress
import com.github.avbox.osc.ui.theme.ContinuousMenuContainer
import com.github.avbox.osc.ui.theme.ContinuousMenuItem
import com.github.avbox.osc.ui.theme.cardContainer
import com.github.avbox.osc.ui.uniqueLazyKeys
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun LayoutSwitchAction(
    selected: SearchLayout,
    onSelect: (SearchLayout) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Icon(
            painter = painterResource(Res.drawable.ic_more_vert),
            contentDescription = stringResource(Res.string.search_result_layout),
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { expanded = true }
                .padding(4.dp)
                .size(22.dp),
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = ContinuousMenuContainer,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = 4.dp,
        ) {
            Column(
                modifier = Modifier
                    .width(156.dp)
                    .padding(horizontal = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LayoutSwitchCard(
                    iconRes = Res.drawable.ic_layout_horizontal,
                    label = stringResource(Res.string.search_result_layout_horizontal),
                    selected = selected == SearchLayout.Horizontal,
                    onClick = {
                        expanded = false
                        onSelect(SearchLayout.Horizontal)
                    },
                )
                LayoutSwitchCard(
                    iconRes = Res.drawable.ic_layout_vertical,
                    label = stringResource(Res.string.search_result_layout_vertical),
                    selected = selected == SearchLayout.Vertical,
                    onClick = {
                        expanded = false
                        onSelect(SearchLayout.Vertical)
                    },
                )
            }
        }
    }
}

@Composable
fun LayoutSwitchCard(
    iconRes: DrawableResource,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ContinuousMenuItem,
        color = MaterialTheme.colorScheme.surfaceBright,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

internal val SearchRailWidth = 140.dp

private val SearchRailFilterHeight = 44.dp

@Composable
fun RailResults(
    hits: List<SearchSourceResult>,
    running: Boolean,
    selectedSource: String?,
    onSelectSource: (String?) -> Unit,
    topPad: Dp,
    railState: LazyListState,
    listState: LazyListState,
    onCardClick: (Movie.Video) -> Unit,
    onCardLongClick: (Movie.Video) -> Unit,
    siteFilterField: (@Composable (query: String, onQueryChange: (String) -> Unit) -> Unit)? = null,
    railItem: (@Composable (name: String, selected: Boolean, onClick: () -> Unit, iconRes: DrawableResource?, modifier: Modifier) -> Unit)? = null,
    resultRow: (@Composable (video: Movie.Video, siteName: String?, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier) -> Unit)? = null,
    railDividerVisible: Boolean = true,
    railSpacing: Dp = 4.dp,
    resultSpacing: Dp = 10.dp,
) {
    val rows = remember(hits, selectedSource) {
        hits
            .filter { selectedSource == null || it.sourceKey == selectedSource }
            .flatMap { result -> result.videos.map { result.sourceName to it } }
    }

    var siteQuery by rememberSaveable { mutableStateOf("") }
    val visibleSites = remember(hits, siteQuery) {
        val keyword = siteQuery.trim()
        if (keyword.isEmpty()) {
            hits
        } else {
            hits.filter { it.sourceName.contains(keyword, ignoreCase = true) }
        }
    }

    val railKeys = remember(visibleSites) { visibleSites.uniqueLazyKeys { "rail_" + it.sourceKey } }

    LaunchedEffect(selectedSource) {
        if (rows.isNotEmpty()) listState.scrollToItem(0)
    }

    val focusManager = LocalFocusManager.current
    val outerPadding = if (isDesktopPlatform()) 24.dp else 12.dp
    val railWidth = SearchRailWidth + (outerPadding - 12.dp)

    Row(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = railState,
            modifier = Modifier
                .width(railWidth)
                .clearFocusOnDrag(focusManager),
            contentPadding = PaddingValues(start = outerPadding, end = 10.dp, top = topPad + 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(railSpacing),
        ) {
            item(key = "rail_filter") {
                if (siteFilterField == null) {
                    RailSiteFilterField(
                        query = siteQuery,
                        onQueryChange = { siteQuery = it },
                    )
                } else {
                    siteFilterField(siteQuery) { siteQuery = it }
                }
            }
            item(key = "rail_all") {
                val name = stringResource(Res.string.common_all)
                if (railItem == null) {
                    SearchRailItem(
                        name = name,
                        selected = selectedSource == null,
                        onClick = { onSelectSource(null) },
                        iconRes = Res.drawable.ic_apps,
                    )
                } else {
                    railItem(name, selectedSource == null, { onSelectSource(null) }, Res.drawable.ic_apps, Modifier)
                }
            }
            itemsIndexed(visibleSites, key = { index, _ -> railKeys.getOrElse(index) { "__idx_$index" } }) { _, result ->
                val selected = selectedSource == result.sourceKey
                val onSelect = { onSelectSource(result.sourceKey) }
                val itemModifier = Modifier.animateItem(
                    fadeInSpec = motionEffectsSpec(),
                    placementSpec = motionSpatialSpec(),
                    fadeOutSpec = motionEffectsSpec(),
                )
                if (railItem == null) {
                    SearchRailItem(
                        name = result.sourceName,
                        selected = selected,
                        onClick = onSelect,
                        modifier = itemModifier,
                    )
                } else {
                    railItem(result.sourceName, selected, onSelect, null, itemModifier)
                }
            }
        }
        if (railDividerVisible) {
            VerticalDivider(
                modifier = Modifier.padding(top = topPad + 8.dp, bottom = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            )
        }
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .clearFocusOnDrag(focusManager),
        ) {
            val columns = WindowSize.rowColumns((maxWidth - (10.dp + outerPadding)).value.toInt(), 3)
            val pageRows = remember(rows, columns) { rows.chunked(columns) }
            val pageRowKeys = remember(pageRows) {
                pageRows.uniqueLazyKeys { chunk ->
                    chunk.joinToString("|") { "${it.second.sourceKey.orEmpty()}:${it.second.id.orEmpty()}" }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 10.dp, end = outerPadding, top = topPad + 8.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(resultSpacing),
            ) {
                if (running) {
                    item(key = "rail_progress") {
                        PlatformLinearProgress(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                        )
                    }
                }
                itemsIndexed(
                    pageRows,
                    key = { index, _ -> pageRowKeys.getOrElse(index) { "__idx_$index" } },
                ) { _, chunk ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        chunk.forEach { (siteName, video) ->
                            val siteLabel = siteName.takeIf { selectedSource == null }
                            if (resultRow == null) {
                                SearchResultRow(
                                    video = video,
                                    siteName = siteLabel,
                                    onClick = { onCardClick(video) },
                                    onLongClick = { onCardLongClick(video) },
                                    modifier = Modifier.weight(1f),
                                )
                            } else {
                                resultRow(
                                    video,
                                    siteLabel,
                                    { onCardClick(video) },
                                    { onCardLongClick(video) },
                                    Modifier.weight(1f),
                                )
                            }
                        }
                        repeat(columns - chunk.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (rows.isEmpty() && !running) {
                    item(key = "rail_empty") {
                        Text(
                            text = stringResource(Res.string.search_site_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RailSiteFilterField(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var fieldFocused by remember { mutableStateOf(false) }
    ClearFocusOnImeDismiss(focusManager, fieldFocused)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SearchRailFilterHeight)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.cardContainer)
            .clickable { focusRequester.requestFocus() },
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_filter_alt),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            HoistedBasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester)
                    .onFocusChanged { fieldFocused = it.isFocused },
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { focusManager.clearFocus() },
                decorator = TextFieldDecorator { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.search_site_filter_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(Res.string.common_clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onQueryChange("") }
                        .padding(2.dp)
                        .size(16.dp),
                )
            }
        }
    }
}

@Composable
fun SearchRailItem(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    iconRes: DrawableResource? = null,
    modifier: Modifier = Modifier,
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceBright,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (iconRes != null) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SearchResultRow(
    video: Movie.Video,
    siteName: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PressableCard(
        onClick = onClick,
        onLongClick = onLongClick,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .background(MaterialTheme.colorScheme.cardContainer),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VodPoster(
                name = video.name,
                pic = video.pic,
                year = video.year,
                sourceKey = video.sourceKey,
                tmdbCacheOnly = true,
                altName = video.en,
                modifier = Modifier
                    .width(68.dp)
                    .fillMaxHeight(),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = video.name ?: "",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!video.note.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = video.note.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val meta = searchMetaText(video)
                    if (meta.isNotEmpty()) {
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    if (siteName != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = siteName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .widthIn(max = 90.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

fun searchMetaText(video: Movie.Video): String = listOfNotNull(
    video.year.takeIf { it > 0 }?.toString(),
    video.area?.takeIf { it.isNotBlank() },
    video.type?.takeIf { it.isNotBlank() },
).joinToString(" · ")
