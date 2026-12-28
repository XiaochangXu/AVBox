package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.ui.LayoutSwitchAction
import com.github.avbox.osc.ui.SearchEmptyBox
import com.github.avbox.osc.ui.SearchIdleContent
import com.github.avbox.osc.ui.SearchResultsSection
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.ic_arrow_left
import com.github.avbox.shared.ui.resources.search_no_site
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

private const val SuggestDebounceMs = 120L

@Composable
internal fun DesktopSearchPage(
    search: DesktopSearchController,
    initialQuery: String?,
    onBack: () -> Unit,
    onOpenCard: (Movie.Video) -> Unit,
    onLongPressCard: (Movie.Video) -> Unit,
    onOpenAll: (String, String) -> Unit,
) {
    LaunchedEffect(search) {
        search.start()
        if (!initialQuery.isNullOrEmpty() && search.results.isEmpty() && !search.running) {
            search.search(initialQuery)
        }
    }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    LaunchedEffect(search.query) {
        val keyword = search.query.trim()
        if (keyword.isEmpty()) {
            search.clearSuggest()
        } else {
            if (keyword.length > 1) delay(SuggestDebounceMs)
            search.fetchSuggest(keyword)
        }
    }

    fun submit(text: String) {
        focusManager.clearFocus()
        search.search(text)
    }

    AppTopBarScaffold(
        collapseEnabled = false,
        navigationIcon = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_left),
                    contentDescription = stringResource(Res.string.common_back),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        titleContent = {
            SearchField(
                query = search.query,
                onQueryChange = { search.query = it },
                onSearch = { submit(search.query) },
                onClear = { search.reset() },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp),
                trailing = {
                    LayoutSwitchAction(
                        selected = search.resultLayout,
                        onSelect = { search.selectLayout(it) },
                    )
                },
            )
        },
    ) { topPad, _ ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(DesktopTags.SEARCH_PAGE)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { focusManager.clearFocus() })
                },
        ) {
            if (search.results.isEmpty() && !search.running && search.sitesEmpty) {
                SearchEmptyBox(text = stringResource(Res.string.search_no_site))
            } else if (search.results.isEmpty() && !search.running) {
                SearchIdleContent(
                    history = search.history,
                    hotSearch = search.hotSearch,
                    suggest = search.suggest,
                    query = search.query,
                    topPad = topPad,
                    incognito = UiSettingsStore.state.collectAsState().value.incognito,
                    onSearch = { submit(it) },
                    onClearHistory = search::clearHistory,
                    onRemoveHistory = search::removeHistory,
                )
            } else {
                SearchResultsSection(
                    tmdbCache = search,
                    results = search.results,
                    running = search.running,
                    selectedSource = search.selectedSource,
                    onSelectSource = {
                        focusManager.clearFocus()
                        search.selectSource(it)
                    },
                    resultLayout = search.resultLayout,
                    railDividerVisible = false,
                    listState = listState,
                    searchedTitle = search.searchedTitle,
                    exactMatch = search.exactMatch,
                    topPad = topPad,
                    onCardClick = onOpenCard,
                    onCardLongClick = onLongPressCard,
                    onOpenAll = { videos, name ->
                        val key = search.results
                            .firstOrNull { it.sourceName == name && it.videos == videos }
                            ?.sourceKey
                            ?: search.results.firstOrNull { it.sourceName == name }?.sourceKey
                        if (key != null) onOpenAll(key, name)
                    },
                )
            }
        }
    }
}
