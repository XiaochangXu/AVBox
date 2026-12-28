package com.github.avbox.osc.ui.page

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.avbox.osc.ui.components.CouiSettingsDivider
import com.github.avbox.osc.ui.components.CouiSettingsGroup
import com.github.avbox.osc.ui.components.CouiSettingsOptionMenuRow
import com.github.avbox.osc.ui.components.CouiSettingsRow
import com.github.avbox.shared.ui.resources.*
import com.itos.coui.theme.CouiColor
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource

internal val SettingsRowMinHeight = 52.dp

internal const val HeaderDohTitle = "DOH"

internal enum class SettingsIconTone { Blue, Green, Yellow, Orange, Red, Cyan }

internal fun SettingsIconTone.tint(dark: Boolean): Color = when (this) {
    SettingsIconTone.Blue -> if (dark) CouiColor.Night.BLUE else CouiColor.Day.BLUE
    SettingsIconTone.Green -> if (dark) CouiColor.Night.GREEN else CouiColor.Day.GREEN
    SettingsIconTone.Yellow -> if (dark) CouiColor.Night.YELLOW else CouiColor.Day.YELLOW
    SettingsIconTone.Orange -> if (dark) CouiColor.Night.ORANGE else CouiColor.Day.ORANGE
    SettingsIconTone.Red -> if (dark) CouiColor.Night.RED else CouiColor.Day.RED
    SettingsIconTone.Cyan -> if (dark) CouiColor.Night.CYAN_BLUE else CouiColor.Day.CYAN_BLUE
}

/**
 * 设置页条目：可点行 / 选项行 / 二级页命中行。
 * 新增顶层设置项只需往 [settingsGroups] 的列表里加一条；二级页条目见 [secondarySettingsSearchEntries]。
 */
internal sealed interface SettingsEntry {
    val searchText: List<String>
}

internal class SettingsNavEntry(
    val title: String,
    val iconRes: DrawableResource,
    val tone: SettingsIconTone? = null,
    subtitle: String = "",
    val valueText: String? = null,
    val showChevron: Boolean = true,
    val pressFeedback: Boolean = true,
    extraSearchText: List<String> = emptyList(),
    val onClick: () -> Unit,
) : SettingsEntry {
    override val searchText: List<String> = listOf(title, subtitle) + extraSearchText
}

internal class SettingsOptionEntry(
    val title: String,
    val iconRes: DrawableResource,
    val tone: SettingsIconTone,
    val options: List<String>,
    val selectedIndex: Int,
    val valueText: String? = null,
    subtitle: String = "",
    extraSearchText: List<String> = emptyList(),
    val onSelect: (Int) -> Unit,
) : SettingsEntry {
    override val searchText: List<String> = listOf(title, subtitle) + extraSearchText
}

/**
 * 命中二级页设置项的跳转行：标题是那一条设置项，副标题标出它所在的页面。
 * 只由 [secondarySettingsSearchEntries] 产出，不参与正常分组。
 */
internal class SettingsDeepLinkEntry(
    val title: String,
    val pageLabel: String,
    val iconRes: DrawableResource,
    val tone: SettingsIconTone? = null,
    extraSearchText: List<String> = emptyList(),
    val onClick: () -> Unit,
) : SettingsEntry {
    /** 页面名不进匹配面：搜「播放」应只命中原有的「播放设置」行，而不是它下面每一行。 */
    override val searchText: List<String> = listOf(title) + extraSearchText
}

/** 分组标题为 null 时沿用无标题卡片（顶层三组）；搜索命中的二级页条目单独成组并带标题。 */
internal class SettingsGroup(val title: String?, val entries: List<SettingsEntry>)

/**
 * 构建并过滤设置页分组。返回的组已按 [query] 过滤，空组被丢弃。
 * 搜索口径与拆分前一致：标题 / 副标题 / 补充关键词三者任一命中即显示；
 * 另有[二级页设置项][secondarySettingsSearchEntries]单独成组排在末尾。
 */
@Composable
internal fun settingsGroups(
    ui: SettingsPageUi,
    actions: SettingsPageActions,
    openConfigPage: (ConfigMode) -> Unit,
    showLive: Boolean,
    query: String,
    clearCacheOpen: Boolean,
    aboutOpen: Boolean,
    onOpenClearCache: () -> Unit,
    onOpenAbout: () -> Unit,
): List<SettingsGroup> {
    val configGroupTitle = stringResource(Res.string.settings_config_manage)
    val configSearchText = listOf(configGroupTitle)

    val main = buildList {
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.common_vod),
                subtitle = stringResource(Res.string.settings_config_manage_subtitle),
                iconRes = Res.drawable.ic_config_vod,
                tone = SettingsIconTone.Blue,
                extraSearchText = configSearchText,
                onClick = { openConfigPage(ConfigMode.Vod) },
            ),
        )
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.common_live),
                subtitle = stringResource(Res.string.settings_config_manage_live_subtitle),
                iconRes = Res.drawable.ic_config_live,
                tone = SettingsIconTone.Green,
                extraSearchText = configSearchText,
                onClick = { openConfigPage(ConfigMode.Live) },
            ),
        )
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.common_tmdb),
                subtitle = stringResource(Res.string.settings_config_manage_tmdb_subtitle),
                iconRes = Res.drawable.ic_config_tmdb,
                tone = SettingsIconTone.Orange,
                extraSearchText = configSearchText,
                onClick = { openConfigPage(ConfigMode.Tmdb) },
            ),
        )
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.settings_theme),
                subtitle = stringResource(Res.string.settings_theme_subtitle),
                iconRes = Res.drawable.ic_settings_theme,
                tone = SettingsIconTone.Yellow,
                onClick = actions.openTheme,
            ),
        )
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.settings_play),
                subtitle = stringResource(Res.string.settings_play_subtitle),
                iconRes = Res.drawable.ic_settings_play,
                tone = SettingsIconTone.Cyan,
                onClick = actions.openPlaySettings,
            ),
        )
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.settings_preference_title),
                subtitle = stringResource(Res.string.settings_preference_subtitle),
                iconRes = Res.drawable.ic_settings_preference,
                tone = SettingsIconTone.Blue,
                onClick = actions.openPreference,
            ),
        )
        actions.openLogs?.let { openLogs ->
            add(
                SettingsNavEntry(
                    title = stringResource(Res.string.settings_logs_title),
                    subtitle = stringResource(Res.string.settings_logs_subtitle),
                    iconRes = Res.drawable.ic_tab_log,
                    tone = SettingsIconTone.Orange,
                    onClick = openLogs,
                ),
            )
        }
    }

    val options = buildList {
        if (showLive) {
            add(
                SettingsOptionEntry(
                    title = stringResource(Res.string.settings_default_page),
                    subtitle = stringResource(Res.string.settings_default_page_subtitle),
                    iconRes = Res.drawable.ic_settings_start,
                    tone = SettingsIconTone.Blue,
                    valueText = stringResource(
                        if (ui.defaultLoadLive) Res.string.common_live else Res.string.common_vod,
                    ),
                    options = listOf(
                        stringResource(Res.string.common_vod),
                        stringResource(Res.string.common_live),
                    ),
                    selectedIndex = if (ui.defaultLoadLive) 1 else 0,
                    onSelect = { index -> actions.setDefaultLoadLive(index == 1) },
                ),
            )
        }
        add(
            SettingsOptionEntry(
                title = stringResource(Res.string.settings_history_limit),
                subtitle = stringResource(Res.string.settings_history_limit_subtitle),
                iconRes = Res.drawable.ic_settings_history,
                tone = SettingsIconTone.Cyan,
                valueText = ui.historyLimitLabel,
                options = ui.historyLimitOptions,
                selectedIndex = ui.historyNumIndex,
                onSelect = actions.setHistoryLimit,
            ),
        )
        add(
            SettingsNavEntry(
                title = stringResource(Res.string.settings_clear_cache),
                subtitle = stringResource(Res.string.settings_clear_cache_subtitle),
                iconRes = Res.drawable.ic_delete,
                tone = SettingsIconTone.Red,
                valueText = ui.cacheSizeText,
                showChevron = false,
                pressFeedback = !clearCacheOpen,
                onClick = onOpenClearCache,
            ),
        )
        add(
            SettingsOptionEntry(
                title = HeaderDohTitle,
                subtitle = stringResource(Res.string.settings_doh_subtitle),
                iconRes = Res.drawable.ic_settings_doh,
                tone = SettingsIconTone.Green,
                valueText = ui.dohOptions.getOrNull(ui.dohIndex) ?: stringResource(Res.string.common_off),
                options = ui.dohOptions,
                selectedIndex = ui.dohIndex,
                onSelect = actions.setDohIndex,
            ),
        )
    }

    val about = listOf(
        SettingsNavEntry(
            title = stringResource(Res.string.settings_about),
            subtitle = stringResource(Res.string.settings_about_subtitle),
            iconRes = Res.drawable.ic_settings_about,
            tone = SettingsIconTone.Blue,
            pressFeedback = !aboutOpen,
            onClick = onOpenAbout,
        ),
        SettingsNavEntry(
            title = stringResource(Res.string.settings_github),
            subtitle = stringResource(Res.string.settings_github_subtitle),
            iconRes = Res.drawable.ic_settings_github,
            onClick = actions.openGithub,
        ),
    )

    val local = listOf(main, options, about)
        .map { group -> group.filter { it.matches(query) } }
        .filter { it.isNotEmpty() }
        .map { SettingsGroup(title = null, entries = it) }
    val deepLinks = if (query.isEmpty()) {
        emptyList()
    } else {
        secondarySettingsSearchEntries(actions).filter { it.matches(query) }
    }
    return if (deepLinks.isEmpty()) {
        local
    } else {
        local + SettingsGroup(
            title = stringResource(Res.string.settings_search_secondary),
            entries = deepLinks,
        )
    }
}

private fun SettingsEntry.matches(query: String): Boolean =
    query.isEmpty() || searchText.any { it.contains(query, ignoreCase = true) }

@Composable
internal fun SettingsGroupBlock(entries: List<SettingsEntry>, dark: Boolean, title: String? = null) {
    CouiSettingsGroup(title = title) {
        entries.forEachIndexed { index, entry ->
            if (index > 0) CouiSettingsDivider()
            when (entry) {
                is SettingsNavEntry -> CouiSettingsRow(
                    title = entry.title,
                    modifier = Modifier.heightIn(min = SettingsRowMinHeight),
                    valueText = entry.valueText,
                    leadingIconRes = entry.iconRes,
                    leadingIconTint = entry.tone?.tint(dark),
                    showChevron = entry.showChevron,
                    pressFeedback = entry.pressFeedback,
                    onClick = entry.onClick,
                )

                is SettingsOptionEntry -> CouiSettingsOptionMenuRow(
                    title = entry.title,
                    options = entry.options,
                    selectedIndex = entry.selectedIndex,
                    onSelect = entry.onSelect,
                    minHeight = SettingsRowMinHeight,
                    valueText = entry.valueText,
                    leadingIconRes = entry.iconRes,
                    leadingIconTint = entry.tone.tint(dark),
                )

                is SettingsDeepLinkEntry -> CouiSettingsRow(
                    title = entry.title,
                    subtitle = entry.pageLabel,
                    modifier = Modifier.heightIn(min = SettingsRowMinHeight),
                    leadingIconRes = entry.iconRes,
                    leadingIconTint = entry.tone?.tint(dark),
                    showChevron = true,
                    onClick = entry.onClick,
                )
            }
        }
    }
}
