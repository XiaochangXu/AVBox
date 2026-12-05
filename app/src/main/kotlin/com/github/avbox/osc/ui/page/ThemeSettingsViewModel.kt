package com.github.avbox.osc.ui.page

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.data.settings.GlassSettingsStore
import com.github.avbox.osc.data.settings.ThemeSettingsStore
import com.github.avbox.osc.ui.settings.GlassSettingsActions
import com.github.avbox.osc.ui.settings.ThemeSettingsActions
import com.github.avbox.osc.ui.settings.glassSettingsActions
import com.github.avbox.osc.ui.settings.themeSettingsActions
import com.github.avbox.osc.ui.settings.toUi
import com.github.avbox.osc.ui.theme.LiquidGlassConfig
import com.github.avbox.osc.ui.theme.ThemeConfig
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class ThemeSettingsViewModel : ViewModel() {

    val theme: StateFlow<ThemeConfig> = ThemeSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeSettingsStore.current.toUi())

    val glass: StateFlow<LiquidGlassConfig> = GlassSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, GlassSettingsStore.current.toUi())

    val themeActions: ThemeSettingsActions = themeSettingsActions()

    val glassActions: GlassSettingsActions = glassSettingsActions()
}
