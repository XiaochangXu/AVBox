package com.github.avbox.osc.ui.page

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.data.settings.SearchSettingsStore
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.event.UiChange
import com.github.avbox.osc.event.UiEvents
import com.github.avbox.osc.ui.settings.DanmuSettingsActions
import com.github.avbox.osc.ui.settings.DanmuSettingsUi
import com.github.avbox.osc.ui.settings.PlaybackSettingsActions
import com.github.avbox.osc.ui.settings.PlaybackSettingsUi
import com.github.avbox.osc.ui.settings.SearchSettingsUi
import com.github.avbox.osc.ui.settings.UiSettingsActions
import com.github.avbox.osc.ui.settings.UiSettingsUi
import com.github.avbox.osc.ui.settings.danmuSettingsActions
import com.github.avbox.osc.ui.settings.playbackSettingsActions
import com.github.avbox.osc.ui.settings.toUi
import com.github.avbox.osc.ui.settings.uiSettingsActions
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class PreferenceSettingsViewModel : ViewModel() {

    val searchSettings: StateFlow<SearchSettingsUi> = SearchSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, SearchSettingsStore.current.toUi())

    val uiSettings: StateFlow<UiSettingsUi> = UiSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiSettingsStore.current.toUi())

    val uiActions: UiSettingsActions = uiSettingsActions()

    val danmuSettings: StateFlow<DanmuSettingsUi> = DanmuSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DanmuSettingsStore.current.toUi())

    val danmuActions: DanmuSettingsActions = danmuSettingsActions()

    val playbackSettings: StateFlow<PlaybackSettingsUi> = PlaybackSettingsStore.state
        .map { it.toUi() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, PlaybackSettingsStore.current.toUi())

    val playbackActions: PlaybackSettingsActions = playbackSettingsActions()

    fun setSearchThreads(value: Int) = SearchSettingsStore.setSearchThreads(value)

    fun setHistoryMerge(value: Boolean) {
        SearchSettingsStore.setHistoryMerge(value)
        UiEvents.post(UiChange.HistoryChanged)
    }
}
