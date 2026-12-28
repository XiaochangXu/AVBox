package com.github.avbox.osc.ui.page

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.avbox.osc.ui.components.AVBoxAlertDialog
import com.github.avbox.osc.ui.components.AVBoxBottomSheet
import com.github.avbox.osc.ui.components.AppTopBarScaffold
import com.github.avbox.osc.ui.components.LocalSheetDismissThen
import com.github.avbox.osc.ui.components.SettingsCard
import com.github.avbox.osc.ui.components.SettingsGroup
import com.github.avbox.osc.ui.components.SettingsOptionMenuRow
import com.github.avbox.osc.ui.components.SettingsRow
import com.github.avbox.osc.ui.components.settingsCardPosition
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.ui.platform.appBadgeShape
import com.github.avbox.osc.ui.settings.SettingsLinks
import com.github.avbox.shared.ui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

const val AppDisplayName = "AudioVideoBox"

@Stable
data class SettingsPageUi(
    val versionName: String = "",
    val appIcon: Painter? = null,
    val cacheSizeText: String = "",
    val defaultLoadLive: Boolean = false,
    val historyLimitLabel: String = "",
    val historyLimitOptions: List<String> = emptyList(),
    val historyNumIndex: Int = 0,
    val dohOptions: List<String> = emptyList(),
    val dohIndex: Int = 0,
)

@Immutable
data class SettingsPageActions(
    val openConfigManage: () -> Unit,
    val openTheme: () -> Unit,
    val openPlaySettings: () -> Unit,
    val openPreference: () -> Unit,
    val openLogs: (() -> Unit)? = null,
    val openGithub: () -> Unit,
    val setDefaultLoadLive: (Boolean) -> Unit,
    val setHistoryLimit: (Int) -> Unit,
    val setDohIndex: (Int) -> Unit,
    val clearCache: (onCleared: () -> Unit) -> Unit,
)

/** 设置页条目；新增设置项只往 [settingsGroups] 里加一条。 */
private sealed interface SettingsItem {
    val overlay: (@Composable () -> Unit)?
}

private class SettingsNavItem(
    val title: String,
    val subtitle: String,
    val iconRes: DrawableResource,
    val valueText: String? = null,
    val onClick: () -> Unit,
    override val overlay: (@Composable () -> Unit)? = null,
) : SettingsItem

private class SettingsOptionItem(
    val title: String,
    val subtitle: String,
    val iconRes: DrawableResource,
    val options: List<String>,
    val selectedIndex: Int,
    val valueText: String?,
    val onSelect: (Int) -> Unit,
) : SettingsItem {
    override val overlay: (@Composable () -> Unit)? = null
}

enum class SettingsPageSection { NAV_LINKS, OPTIONS, ABOUT }

@Composable
fun SettingsPage(
    ui: SettingsPageUi,
    actions: SettingsPageActions,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    showLive: Boolean = true,
    sections: List<SettingsPageSection> = SettingsPageSection.entries,
    showHeaderCard: Boolean = true,
    title: String? = null,
    showHistoryLimit: Boolean = true,
    showDoh: Boolean = true,
) {
    val navStart = contentPadding.calculateStartPadding(LocalLayoutDirection.current)
    val navBottom = contentPadding.calculateBottomPadding()
    var aboutSheet by remember { mutableStateOf(false) }
    var clearCacheDialog by rememberSaveable { mutableStateOf(false) }
    val cacheClearedText = stringResource(Res.string.toast_cache_cleared)
    val listState = rememberScrollState()

    val allGroups = settingsGroups(
        ui = ui,
        actions = actions,
        showLive = showLive,
        showHistoryLimit = showHistoryLimit,
        showDoh = showDoh,
        onOpenClearCache = { clearCacheDialog = true },
        onOpenAbout = { aboutSheet = true },
        clearCacheOverlay = {
            SettingsClearCacheDialog(
                visible = clearCacheDialog,
                onDismiss = { clearCacheDialog = false },
                onConfirm = {
                    clearCacheDialog = false
                    actions.clearCache { PlatformToast.show(cacheClearedText, true) }
                },
            )
        },
    )
    val groups = SettingsPageSection.entries.zip(allGroups)
        .filter { (section, _) -> section in sections }
        .map { it.second }
    val pageTitle = title ?: stringResource(Res.string.tab_mine)

    AppTopBarScaffold(
        collapseEnabled = false,
        topBarStartInset = navStart,
        titleContent = {
            Text(
                text = pageTitle,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    ) { topPad, _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(listState)
                .padding(horizontal = 24.dp)
                .padding(start = navStart, bottom = 8.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(28.dp),
        ) {
            Spacer(Modifier.height(topPad - 20.dp))

            if (showHeaderCard) {
                AppInfoHeaderCard(versionName = ui.versionName, appIcon = ui.appIcon)
            }

            groups.forEach { entries -> SettingsCardColumn(entries) }
        }
    }

    if (aboutSheet) {
        AboutSheet(versionName = ui.versionName, onDismiss = { aboutSheet = false })
    }
}

@Composable
private fun settingsGroups(
    ui: SettingsPageUi,
    actions: SettingsPageActions,
    showLive: Boolean,
    showHistoryLimit: Boolean,
    showDoh: Boolean,
    onOpenClearCache: () -> Unit,
    onOpenAbout: () -> Unit,
    clearCacheOverlay: @Composable () -> Unit,
): List<List<SettingsItem>> {
    val navEntries = buildList {
        add(
            SettingsNavItem(
                title = stringResource(Res.string.settings_config_manage),
                subtitle = stringResource(Res.string.settings_config_manage_subtitle),
                iconRes = Res.drawable.ic_settings_api,
                onClick = actions.openConfigManage,
            ),
        )
        add(
            SettingsNavItem(
                title = stringResource(Res.string.settings_theme),
                subtitle = stringResource(Res.string.settings_theme_subtitle),
                iconRes = Res.drawable.ic_settings_theme,
                onClick = actions.openTheme,
            ),
        )
        add(
            SettingsNavItem(
                title = stringResource(Res.string.settings_play),
                subtitle = stringResource(Res.string.settings_play_subtitle),
                iconRes = Res.drawable.ic_settings_play,
                onClick = actions.openPlaySettings,
            ),
        )
        add(
            SettingsNavItem(
                title = stringResource(Res.string.settings_preference_title),
                subtitle = stringResource(Res.string.settings_preference_subtitle),
                iconRes = Res.drawable.ic_settings_preference,
                onClick = actions.openPreference,
            ),
        )
        actions.openLogs?.let { openLogs ->
            add(
                SettingsNavItem(
                    title = stringResource(Res.string.settings_logs_title),
                    subtitle = stringResource(Res.string.settings_logs_subtitle),
                    iconRes = Res.drawable.ic_tab_log,
                    onClick = openLogs,
                ),
            )
        }
    }

    val optionEntries = buildList {
        if (showLive) {
            add(
                SettingsOptionItem(
                    title = stringResource(Res.string.settings_default_page),
                    subtitle = stringResource(Res.string.settings_default_page_subtitle),
                    iconRes = Res.drawable.ic_settings_start,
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
        if (showHistoryLimit) {
            add(
                SettingsOptionItem(
                    title = stringResource(Res.string.settings_history_limit),
                    subtitle = stringResource(Res.string.settings_history_limit_subtitle),
                    iconRes = Res.drawable.ic_settings_history,
                    valueText = ui.historyLimitLabel,
                    options = ui.historyLimitOptions,
                    selectedIndex = ui.historyNumIndex,
                    onSelect = actions.setHistoryLimit,
                ),
            )
        }
        add(
            SettingsNavItem(
                title = stringResource(Res.string.settings_clear_cache),
                subtitle = stringResource(Res.string.settings_clear_cache_subtitle),
                iconRes = Res.drawable.ic_delete,
                valueText = ui.cacheSizeText,
                onClick = onOpenClearCache,
                overlay = clearCacheOverlay,
            ),
        )
        if (showDoh) {
            add(
                SettingsOptionItem(
                    title = "DOH",
                    subtitle = stringResource(Res.string.settings_doh_subtitle),
                    iconRes = Res.drawable.ic_settings_doh,
                    valueText = ui.dohOptions.getOrNull(ui.dohIndex) ?: stringResource(Res.string.common_off),
                    options = ui.dohOptions,
                    selectedIndex = ui.dohIndex,
                    onSelect = actions.setDohIndex,
                ),
            )
        }
    }

    val aboutEntries = listOf(
        SettingsNavItem(
            title = stringResource(Res.string.settings_about),
            subtitle = stringResource(Res.string.settings_about_subtitle),
            iconRes = Res.drawable.ic_settings_about,
            onClick = onOpenAbout,
        ),
        SettingsNavItem(
            title = stringResource(Res.string.settings_github),
            subtitle = stringResource(Res.string.settings_github_subtitle),
            iconRes = Res.drawable.ic_settings_github,
            onClick = actions.openGithub,
        ),
    )

    return listOf(navEntries, optionEntries, aboutEntries)
}

@Composable
private fun SettingsCardColumn(entries: List<SettingsItem>) {
    SettingsGroup(title = null) {
        entries.forEachIndexed { index, entry ->
            SettingsCard(settingsCardPosition(index, entries.size)) {
                when (entry) {
                    is SettingsNavItem -> SettingsRow(
                        title = entry.title,
                        subtitle = entry.subtitle,
                        valueText = entry.valueText,
                        leadingIconRes = entry.iconRes,
                        onClick = entry.onClick,
                    )

                    is SettingsOptionItem -> SettingsOptionMenuRow(
                        title = entry.title,
                        subtitle = entry.subtitle,
                        valueText = entry.valueText,
                        options = entry.options,
                        selectedIndex = entry.selectedIndex,
                        onSelect = entry.onSelect,
                        leadingIconRes = entry.iconRes,
                    )
                }
                entry.overlay?.invoke()
            }
        }
    }
}

@Composable
private fun SettingsClearCacheDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    if (!visible) return
    val dismissThen = LocalSheetDismissThen.current
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_clear_cache)) },
        text = { Text(stringResource(Res.string.settings_clear_cache_confirm_text)) },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
        },
        confirmButton = {
            TextButton(onClick = { dismissThen(onConfirm) }) {
                Text(stringResource(Res.string.common_confirm))
            }
        },
    )
}

@Composable
private fun AboutSheet(versionName: String, onDismiss: () -> Unit) {
    AVBoxBottomSheet(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.settings_about),
        modifier = Modifier.fillMaxHeight(AboutSheetHeightFraction),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            if (versionName.isNotEmpty()) {
                Text(
                    text = stringResource(Res.string.settings_about_version, versionName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(Res.string.settings_about_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 8.dp),
            )
            Text(
                text = SettingsLinks.GITHUB_REPO,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private const val AboutSheetHeightFraction = 0.6f

private val HeaderCardShape = RoundedCornerShape(32.dp)

private val VersionPillShape = RoundedCornerShape(24.dp)

private val AppBadgeSize = 76.dp

private const val AppIconGlyphScale = 1.26f

@Composable
private fun AppInfoHeaderCard(versionName: String, appIcon: Painter?) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = scheme.onPrimaryContainer
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HeaderCardShape)
            .background(scheme.primaryContainer)
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(AppBadgeSize)
                    .clip(appBadgeShape())
                    .background(scheme.surfaceBright),
                contentAlignment = Alignment.Center,
            ) {
                if (appIcon != null) {
                    Icon(
                        painter = appIcon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier
                            .size(AppBadgeSize)
                            .scale(AppIconGlyphScale),
                    )
                }
            }
            Spacer(Modifier.width(20.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = AppDisplayName,
                    style = MaterialTheme.typography.headlineMedium,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                )
                Text(
                    text = stringResource(Res.string.settings_app_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.75f),
                )
            }
        }
        VersionPill(versionText = versionName.ifEmpty { "-" })
    }
}

@Composable
private fun VersionPill(versionText: String) {
    val scheme = MaterialTheme.colorScheme
    val contentColor = scheme.onPrimaryContainer
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(VersionPillShape)
            .background(scheme.surfaceContainerLow)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_play_decode),
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(
                text = stringResource(Res.string.settings_app_version),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = 0.75f),
            )
            Text(
                text = versionText,
                style = MaterialTheme.typography.titleLarge,
                fontSize = 16.sp,
                color = contentColor,
            )
        }
    }
}

@Composable
fun TextEditDialog(
    title: String,
    initialText: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    AVBoxAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(Res.string.dialog_api_url_hint)) },
            )
        },
        confirmButton = {
            val dismissThen = LocalSheetDismissThen.current
            TextButton(onClick = { dismissThen { onConfirm(text.trim()) } }) {
                Text(stringResource(Res.string.common_confirm))
            }
        },
    )
}
