package com.github.avbox.osc.ui.settings

import com.github.avbox.osc.data.settings.GlassSettingsSnapshot
import com.github.avbox.osc.data.settings.GlassSettingsStore
import com.github.avbox.osc.data.settings.ThemeSettingsSnapshot
import com.github.avbox.osc.data.settings.ThemeSettingsStore
import com.github.avbox.osc.ui.theme.LiquidGlassConfig
import com.github.avbox.osc.ui.theme.ThemeConfig
import com.github.avbox.osc.ui.theme.paletteStyleByName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal fun ThemeSettingsSnapshot.toUi(): ThemeConfig = ThemeConfig(
    source = source,
    mode = mode,
    seedArgb = seedArgb,
    style = paletteStyleByName(styleName),
    pureBlack = pureBlack,
)

internal fun GlassSettingsSnapshot.toUi(): LiquidGlassConfig = LiquidGlassConfig(
    navbarEnabled = navbarEnabled,
    controlsEnabled = controlsEnabled,
    blurDp = blurDp,
    distortionDp = distortionDp,
    translucency = translucency,
    dispersion = dispersion,
)

internal fun themeSettingsActions(): ThemeSettingsActions = ThemeSettingsActions(
    setSource = ThemeSettingsStore::setSource,
    setMode = ThemeSettingsStore::setMode,
    setSeed = ThemeSettingsStore::setSeed,
    setStyle = { ThemeSettingsStore.setStyle(it.name) },
    setPureBlack = ThemeSettingsStore::setPureBlack,
)

internal fun glassSettingsActions(): GlassSettingsActions = GlassSettingsActions(
    setNavbarEnabled = GlassSettingsStore::setNavbarEnabled,
    setControlsEnabled = GlassSettingsStore::setControlsEnabled,
    setBlurDp = GlassSettingsStore::setBlurDp,
    setDistortionDp = GlassSettingsStore::setDistortionDp,
    setTranslucency = GlassSettingsStore::setTranslucency,
    setDispersion = GlassSettingsStore::setDispersion,
    restoreDefaults = GlassSettingsStore::restoreDefaults,
)

internal object ThemeSettingsFlows {

    val currentTheme: ThemeConfig get() = ThemeSettingsStore.current.toUi()

    val currentGlass: LiquidGlassConfig get() = GlassSettingsStore.current.toUi()

    val theme: Flow<ThemeConfig> = ThemeSettingsStore.state.map { it.toUi() }

    val glass: Flow<LiquidGlassConfig> = GlassSettingsStore.state.map { it.toUi() }
}
