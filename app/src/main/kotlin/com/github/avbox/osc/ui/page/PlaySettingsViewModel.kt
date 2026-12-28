package com.github.avbox.osc.ui.page

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.ui.settings.PlaybackSettingsActions
import com.github.avbox.osc.ui.settings.PlaybackSettingsUi
import com.github.avbox.osc.ui.settings.playbackSettingsActions
import com.github.avbox.osc.ui.settings.toUi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PlaySettingsViewModel : ViewModel() {

    val playbackSettings: StateFlow<PlaybackSettingsUi> = PlaybackSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlaybackSettingsStore.current.toUi())

    val playbackActions: PlaybackSettingsActions = playbackSettingsActions()

    val musicAutoOpenPage: StateFlow<Boolean> = UiSettingsStore.state
        .map { it.musicAutoOpenPage }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiSettingsStore.current.musicAutoOpenPage)

    fun setMusicAutoOpenPage(value: Boolean) = UiSettingsStore.setMusicAutoOpenPage(value)
}
