package com.github.avbox.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsCardPosition
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.SettingsSwitchRow
import com.github.avbox.osc.ui.components.TopBarActionBox
import com.github.avbox.osc.ui.page.TextEditDialog
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_back
import com.github.avbox.shared.ui.resources.common_not_set
import com.github.avbox.shared.ui.resources.common_set
import com.github.avbox.shared.ui.resources.ic_arrow_left
import com.github.avbox.shared.ui.resources.ic_pref_collect_columns
import com.github.avbox.shared.ui.resources.ic_pref_danmu
import com.github.avbox.shared.ui.resources.ic_pref_danmu_api
import com.github.avbox.shared.ui.resources.ic_pref_history_merge
import com.github.avbox.shared.ui.resources.ic_pref_incognito
import com.github.avbox.shared.ui.resources.ic_pref_language
import com.github.avbox.shared.ui.resources.settings_collect_columns
import com.github.avbox.shared.ui.resources.settings_collect_columns_three
import com.github.avbox.shared.ui.resources.settings_collect_columns_two
import com.github.avbox.shared.ui.resources.settings_danmu_api
import com.github.avbox.shared.ui.resources.settings_danmu_switch
import com.github.avbox.shared.ui.resources.settings_group_language_layout
import com.github.avbox.shared.ui.resources.settings_group_play_search
import com.github.avbox.shared.ui.resources.settings_group_privacy
import com.github.avbox.shared.ui.resources.settings_history_merge
import com.github.avbox.shared.ui.resources.settings_incognito
import com.github.avbox.shared.ui.resources.settings_language
import com.github.avbox.shared.ui.resources.settings_language_en
import com.github.avbox.shared.ui.resources.settings_language_restart_message
import com.github.avbox.shared.ui.resources.settings_language_system
import com.github.avbox.shared.ui.resources.settings_language_zh_hans
import com.github.avbox.shared.ui.resources.settings_language_zh_hant_tw
import com.github.avbox.shared.ui.resources.settings_preference_title
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopPreferencePage(onBack: () -> Unit) {
    val uiConfig by UiSettingsStore.state.collectAsState()
    val searchConfig by SearchSettingsStore.state.collectAsState()
    val danmuConfig by DanmuSettingsStore.state.collectAsState()
    var danmuApiDialog by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(DesktopLanguageManager.current()) }
    var restartHint by remember { mutableStateOf(false) }
    val listState = rememberScrollState()

    LaunchedEffect(restartHint) {
        if (restartHint) {
            delay(RESTART_HINT_MILLIS)
            restartHint = false
        }
    }

    AppTopBarScaffold(
        titleContent = {
            Text(
                text = stringResource(Res.string.settings_preference_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        navigationIcon = {
            TopBarActionBox(Res.drawable.ic_arrow_left, stringResource(Res.string.common_back), onClick = onBack)
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(listState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 8.dp),
        ) {
            Spacer(Modifier.height(topPad + 8.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_language_layout)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    LanguageRow(language) { chosen ->
                        language = chosen
                        DesktopLanguageManager.set(chosen)
                        restartHint = true
                    }
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    CollectColumnsRow(uiConfig.collectColumns)
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_privacy)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_history_merge),
                        leadingIconRes = Res.drawable.ic_pref_history_merge,
                        checked = searchConfig.historyMerge,
                        onCheckedChange = {
                            SearchSettingsStore.setHistoryMerge(it)
                            UiEvents.post(UiChange.HistoryChanged)
                        },
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_incognito),
                        leadingIconRes = Res.drawable.ic_pref_incognito,
                        checked = uiConfig.incognito,
                        onCheckedChange = {
                            UiSettingsStore.setIncognito(it)
                            UiEvents.post(UiChange.HistoryChanged)
                        },
                    )
                }
            }

            Spacer(Modifier.height(28.dp))

            SettingsGroup(title = stringResource(Res.string.settings_group_play_search)) {
                SettingsCard(SettingsCardPosition.FIRST) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.settings_danmu_switch),
                        leadingIconRes = Res.drawable.ic_pref_danmu,
                        checked = danmuConfig.open,
                        onCheckedChange = DanmuSettingsStore::setOpen,
                    )
                }
                SettingsCard(SettingsCardPosition.LAST) {
                    SettingsRow(
                        title = stringResource(Res.string.settings_danmu_api),
                        leadingIconRes = Res.drawable.ic_pref_danmu_api,
                        valueText = stringResource(if (danmuConfig.api.isEmpty()) Res.string.common_not_set else Res.string.common_set),
                        onClick = { danmuApiDialog = true },
                    )
                }
            }

            if (restartHint) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(Res.string.settings_language_restart_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(64.dp))
        }
    }

    if (danmuApiDialog) {
        TextEditDialog(
            title = stringResource(Res.string.settings_danmu_api),
            initialText = danmuConfig.api,
            onDismiss = { danmuApiDialog = false },
            onConfirm = { text ->
                DanmuSettingsStore.setApi(text)
                danmuApiDialog = false
            },
        )
    }
}

@Composable
private fun LanguageRow(selected: DesktopLanguage, onSelect: (DesktopLanguage) -> Unit) {
    val options = DesktopLanguage.entries
    val labels = options.map { stringResource(languageLabel(it)) }
    val index = options.indexOf(selected).coerceAtLeast(0)
    SettingsOptionMenuRow(
        title = stringResource(Res.string.settings_language),
        leadingIconRes = Res.drawable.ic_pref_language,
        valueText = labels[index],
        options = labels,
        selectedIndex = index,
        onSelect = { chosen -> options.getOrNull(chosen)?.let(onSelect) },
    )
}

private fun languageLabel(language: DesktopLanguage): StringResource = when (language) {
    DesktopLanguage.System -> Res.string.settings_language_system
    DesktopLanguage.SimplifiedChinese -> Res.string.settings_language_zh_hans
    DesktopLanguage.English -> Res.string.settings_language_en
    DesktopLanguage.TraditionalTW -> Res.string.settings_language_zh_hant_tw
}

private const val RESTART_HINT_MILLIS = 4000L

@Composable
private fun CollectColumnsRow(columns: Int) {
    val options = listOf(
        stringResource(Res.string.settings_collect_columns_three),
        stringResource(Res.string.settings_collect_columns_two),
    )
    val selectedIndex = if (columns == 3) 0 else 1
    SettingsOptionMenuRow(
        title = stringResource(Res.string.settings_collect_columns),
        leadingIconRes = Res.drawable.ic_pref_collect_columns,
        valueText = options[selectedIndex],
        options = options,
        selectedIndex = selectedIndex,
        onSelect = { index -> UiSettingsStore.setCollectColumns(if (index == 0) 3 else 2) },
    )
}
