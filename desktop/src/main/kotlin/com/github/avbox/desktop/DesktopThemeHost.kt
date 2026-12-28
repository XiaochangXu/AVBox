package com.github.avbox.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.github.avbox.osc.data.settings.ThemeSettingsSnapshot
import com.github.avbox.osc.data.settings.ThemeSettingsStore
import com.github.avbox.osc.ui.page.ThemeSettingsScreen
import com.github.avbox.osc.ui.settings.ThemeSettingsActions
import com.github.avbox.osc.ui.theme.AVBoxTheme
import com.github.avbox.osc.ui.theme.ThemeConfig
import com.github.avbox.osc.ui.theme.paletteStyleByName
import com.github.avbox.osc.ui.theme.specVersionByName

@Composable
internal fun DesktopThemeHost(content: @Composable () -> Unit) {
    val theme by ThemeSettingsStore.state.collectAsState()
    AVBoxTheme(
        config = theme.toThemeConfig(),
        content = content,
    )
}

@Composable
internal fun DesktopThemeSettingsPage() {
    val theme by ThemeSettingsStore.state.collectAsState()
    val themeActions = remember { desktopThemeSettingsActions() }
    ThemeSettingsScreen(
        theme = theme.toThemeConfig(),
        themeActions = themeActions,
    )
}

internal fun ThemeSettingsSnapshot.toThemeConfig(): ThemeConfig = ThemeConfig(
    source = source,
    mode = mode,
    seedArgb = seedArgb,
    style = paletteStyleByName(styleName),
    monet = monet,
    specVersion = specVersionByName(specName),
)

private fun desktopThemeSettingsActions(): ThemeSettingsActions = ThemeSettingsActions(
    setSource = ThemeSettingsStore::setSource,
    setMode = ThemeSettingsStore::setMode,
    setSeed = ThemeSettingsStore::setSeed,
    setStyle = { ThemeSettingsStore.setStyle(it.name) },
    setSpec = { ThemeSettingsStore.setSpec(it.name) },
    setMonet = ThemeSettingsStore::setMonet,
)
