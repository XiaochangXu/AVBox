package com.github.avbox.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AVBoxOptionMenuAction
import com.github.avbox.osc.ui.components.SearchField
import com.github.avbox.osc.ui.components.SearchSettingsSheet
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsOptionRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.page.parseSubscribe
import com.github.avbox.osc.ui.theme.continuousCapsule
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.config_empty_subscribe
import com.github.avbox.shared.ui.resources.home_subscription_source
import com.github.avbox.shared.ui.resources.search_settings_title
import com.github.avbox.shared.ui.resources.settings_config_manage
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopTip(message: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.padding(bottom = 40.dp)) {
        Surface(
            shape = continuousCapsule(),
            color = MaterialTheme.colorScheme.inverseSurface,
            tonalElevation = 6.dp,
            modifier = Modifier.testTag(DesktopTags.TIP_LAYER),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
internal fun DesktopSourceSheet(
    configVersion: Int,
    onDismiss: () -> Unit,
    onSelect: (SourceBean) -> Unit,
    onSwitchSubscribe: (String) -> Unit,
    onOpenConfigManage: () -> Unit,
) {
    val config = remember(configVersion) { DesktopConfigStore.current() }
    val subscribes = remember(configVersion) { DesktopConfigStore.subscribes() }
    val activeSubscribe = config.label
    var query by remember { mutableStateOf("") }
    var hint by remember { mutableStateOf("") }
    val filtered = remember(config, query) {
        config.sources.filter { bean ->
            query.isEmpty() ||
                bean.name.orEmpty().contains(query, ignoreCase = true) ||
                bean.key.orEmpty().contains(query, ignoreCase = true)
        }
    }
    val homeKey = config.homeSourceBean()?.key
    val listState = rememberLazyListState()
    LaunchedEffect(filtered, homeKey) {
        val index = filtered.indexOfFirst { it.key == homeKey }
        if (index < 0) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.totalItemsCount }.first { it > 0 }
        listState.scrollToItem(index)
    }
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.home_subscription_source),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        isScrollable = false,
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .testTag(DesktopTags.SOURCE_SHEET),
        ) {
            SearchField(
                query = query,
                onQueryChange = { query = it },
                onSearch = {},
                trailing = if (subscribes.isEmpty()) {
                    null
                } else {
                    {
                        AVBoxOptionMenuAction(
                            options = subscribes.map(::subscribeLabel),
                            selectedIndex = subscribes.indexOfFirst { parseSubscribe(it).url == activeSubscribe },
                            onSelect = { index -> subscribes.getOrNull(index)?.let { parseSubscribe(it).url }?.let(onSwitchSubscribe) },
                            contentDescription = stringResource(Res.string.home_subscription_source),
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            )
            if (hint.isNotEmpty()) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        .testTag(DesktopTags.SOURCE_SHEET_HINT),
                )
            }
            if (filtered.isEmpty()) {
                Text(
                    text = stringResource(Res.string.config_empty_subscribe),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    itemsIndexed(filtered, key = { index, bean -> index.toString() + "_" + bean.key.orEmpty() }) { index, bean ->
                        val unsupported = DesktopSourceSupport.unsupportedLabel(bean)
                        val position = when {
                            filtered.size == 1 -> SettingsCardPosition.SINGLE
                            index == 0 -> SettingsCardPosition.FIRST
                            index == filtered.lastIndex -> SettingsCardPosition.LAST
                            else -> SettingsCardPosition.MIDDLE
                        }
                        SettingsCard(
                            position = position,
                            color = MaterialTheme.colorScheme.surfaceBright,
                        ) {
                            if (unsupported == null) {
                                SettingsOptionRow(
                                    title = bean.name ?: bean.key.orEmpty(),
                                    selected = bean.key == homeKey,
                                    onClick = { onSelect(bean) },
                                )
                            } else {
                                SettingsRow(
                                    title = bean.name ?: bean.key.orEmpty(),
                                    subtitle = unsupported,
                                    onClick = { hint = DesktopSourceSupport.unsupportedDetail(bean).orEmpty() },
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onOpenConfigManage) {
                    Text(stringResource(Res.string.settings_config_manage))
                }
            }
        }
    }
}

@Composable
internal fun DesktopSearchSettingsSheet(
    configVersion: Int,
    onDismiss: () -> Unit,
) {
    val config = remember(configVersion) { DesktopConfigStore.current() }
    var selected by remember(config) { mutableStateOf(DesktopConfigStore.searchKeys(config)) }
    var exactMatch by remember { mutableStateOf(DesktopConfigStore.exactMatch()) }
    SearchSettingsSheet(
        sources = config.sources,
        selected = selected,
        onApplySelection = {
            selected = it
            DesktopConfigStore.setSearchKeys(it)
        },
        exactMatch = exactMatch,
        onExactMatchChange = {
            exactMatch = it
            DesktopConfigStore.setExactMatch(it)
        },
        onDismiss = onDismiss,
        modifier = Modifier.testTag(DesktopTags.SEARCH_SETTINGS_SHEET),
        title = stringResource(Res.string.search_settings_title),
        showPosterStyle = false,
    )
}

private fun subscribeLabel(entry: String): String {
    val subscribe = parseSubscribe(entry)
    return if (subscribe.name != subscribe.url) {
        subscribe.name
    } else {
        subscribe.url.substringAfterLast('/').substringBefore('?').ifEmpty { subscribe.url }
    }
}
