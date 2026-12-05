package com.github.avbox.osc.ui

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.avbox.osc.R
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.api.ConfigRepository
import com.github.avbox.osc.bean.EpgInfo
import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveChannelItem
import com.github.avbox.osc.bean.LiveSettingGroup
import com.github.avbox.osc.bean.LiveSettingItem
import com.github.avbox.osc.data.settings.LiveSettingsStore
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.util.BootGuard
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.KVKeys

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.LanguageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal enum class PageState { LOADING, EMPTY, READY }

internal data class ChannelInfoUi(
    val name: String = "",
    val num: Int = 0,
    val sourceText: String = "",
    val currentEpgTime: String = "",
    val currentEpgTitle: String = "",
    val nextEpgTime: String = "",
    val nextEpgTitle: String = "",
)

internal data class LiveEpgUi(
    val sheetVisible: Boolean = false,
    val channelName: String = "",
    val epgList: List<EpgInfo> = emptyList(),
    val lookBackIndex: Int = -1,
    val canCatchup: Boolean = false,
    val logoUrl: String? = null,
)

internal data class LiveTimeshiftUi(
    val position: Int = 0,
    val duration: Int = 0,
    val isShiyi: Boolean = false,
    val isBackState: Boolean = false,
)

internal data class LiveChannelListUi(
    val rows: List<LiveListRow> = emptyList(),
    val tappedGroupIndex: Int = 0,
    val playingGroupIndex: Int = 0,
    val playingChannelIndex: Int = -1,
    val playingChannel: LiveChannelItem? = null,
    val playingSourceIndex: Int = -1,
    val expandedGroups: Set<Int> = emptySet(),
    val lockedGroups: Set<Int> = emptySet(),
    val confirmedPasswordGroups: Set<Int> = emptySet(),
    val scrollRequestId: Long = 0,
)

internal data class LivePageFrame(
    val pageState: PageState = PageState.LOADING,
    val fullScreen: Boolean = false,
    val rotating: Boolean = false,
    val landscapeNow: Boolean = false,
) {
    val isFullBox: Boolean get() = if (rotating) landscapeNow else fullScreen
}

internal data class LivePlayerUi(
    val playState: PlayState = PlayState.IDLE,
    val snapshotVisible: Boolean = false,
    val snapshotBitmap: Bitmap? = null,
    val resolutionText: String = "",
    val resolutionVisible: Boolean = false,
    val gestureHintText: String? = null,
    val sourceSwitchAttempts: Int = 0,
)

internal data class LiveOverlayUi(
    val visible: Boolean = false,
    val showTimeOn: Boolean = false,
    val showNetSpeedOn: Boolean = false,
    val timeText: String = "",
    val netSpeedText: String = "",
)

internal data class LivePlayUiState(
    val frame: LivePageFrame = LivePageFrame(),
    val player: LivePlayerUi = LivePlayerUi(),
    val overlay: LiveOverlayUi = LiveOverlayUi(),
    val channelInfo: ChannelInfoUi = ChannelInfoUi(),
    val passwordDialogTarget: Pair<Int, Int>? = null,
    val epg: LiveEpgUi = LiveEpgUi(),
    val timeshift: LiveTimeshiftUi = LiveTimeshiftUi(),
    val channelList: LiveChannelListUi = LiveChannelListUi(),
    val settings: LiveSettingsUi = LiveSettingsUi(),
)

internal class LivePlayViewModel : ViewModel() {

    private val _state = MutableStateFlow(LivePlayUiState())
    val state: StateFlow<LivePlayUiState> = _state.asStateFlow()

    internal fun updateEpg(transform: (LiveEpgUi) -> LiveEpgUi) {
        _state.update { it.copy(epg = transform(it.epg)) }
    }

    internal fun updateTimeshift(transform: (LiveTimeshiftUi) -> LiveTimeshiftUi) {
        _state.update { it.copy(timeshift = transform(it.timeshift)) }
    }

    internal fun updateFrame(transform: (LivePageFrame) -> LivePageFrame) {
        _state.update { it.copy(frame = transform(it.frame)) }
    }

    internal fun updatePlayer(transform: (LivePlayerUi) -> LivePlayerUi) {
        _state.update { it.copy(player = transform(it.player)) }
    }

    internal fun updateOverlay(transform: (LiveOverlayUi) -> LiveOverlayUi) {
        _state.update { it.copy(overlay = transform(it.overlay)) }
    }

    internal fun updateChannelInfo(info: ChannelInfoUi) {
        _state.update { it.copy(channelInfo = info) }
    }

    internal fun updatePasswordDialogTarget(target: Pair<Int, Int>?) {
        _state.update { it.copy(passwordDialogTarget = target) }
    }

    internal fun updateLogoUrl(url: String?) {
        updateEpg { it.copy(logoUrl = url) }
    }

    internal fun resetSourceSwitchAttempts() {
        _state.update { it.copy(player = it.player.copy(sourceSwitchAttempts = 0)) }
    }

    internal fun bumpSourceSwitchAttempts(): Int {
        var next = 0
        _state.update {
            next = it.player.sourceSwitchAttempts + 1
            it.copy(player = it.player.copy(sourceSwitchAttempts = next))
        }
        return next
    }

    internal fun updateSourceIndex(index: Int) {
        _state.update { it.copy(channelList = it.channelList.copy(playingSourceIndex = index)) }
    }

    internal fun onPlayStateChanged(playState: PlayState) {
        updatePlayer { it.copy(playState = playState) }
    }

    internal fun setFullscreen(full: Boolean) {
        updateFrame { it.copy(fullScreen = full) }
    }

    internal fun setRotating(rotating: Boolean) {
        updateFrame { it.copy(rotating = rotating) }
    }

    internal fun setLandscapeNow(landscape: Boolean) {
        updateFrame { it.copy(landscapeNow = landscape) }
    }

    internal fun setOverlayVisible(visible: Boolean) {
        updateOverlay { it.copy(visible = visible) }
    }

    internal fun toggleOverlay(): Boolean {
        var next = false
        updateOverlay {
            next = !it.visible
            it.copy(visible = next)
        }
        return next
    }

    internal fun setTimeshiftBack(back: Boolean) {
        updateTimeshift { it.copy(isBackState = back) }
    }

    internal fun setShiyi(shiyi: Boolean) {
        updateTimeshift { it.copy(isShiyi = shiyi) }
    }

    internal fun setLookBackIndex(index: Int) {
        updateEpg { it.copy(lookBackIndex = index) }
    }

    internal fun setEpgList(list: List<EpgInfo>) {
        updateEpg { it.copy(epgList = list) }
    }

    internal fun setEpgChannelName(name: String) {
        updateEpg { it.copy(channelName = name) }
    }

    internal fun setCanCatchup(can: Boolean) {
        updateEpg { it.copy(canCatchup = can) }
    }

    internal fun showEpgSheet() {
        updateEpg { it.copy(sheetVisible = true) }
    }

    internal fun hideEpgSheet() {
        updateEpg { it.copy(sheetVisible = false) }
    }

    internal fun hideSettingsSheet() {
        updateSettings { it.copy(sheetVisible = false) }
    }

    internal fun setPlayingGroupIndex(index: Int) {
        updateChannelList { it.copy(playingGroupIndex = index) }
    }

    internal fun setPlayingChannelIndex(index: Int) {
        updateChannelList { it.copy(playingChannelIndex = index) }
    }

    internal fun setPlayingChannel(item: LiveChannelItem?) {
        updateChannelList { it.copy(playingChannel = item) }
    }

    internal fun setTappedGroupIndex(index: Int) {
        updateChannelList { it.copy(tappedGroupIndex = index) }
    }

    internal fun expandChannelGroup(index: Int) {
        updateChannelList { it.copy(expandedGroups = it.expandedGroups + index) }
    }

    internal fun collapseChannelGroup(index: Int) {
        updateChannelList { it.copy(expandedGroups = it.expandedGroups - index) }
    }

    internal fun requestChannelScroll() {
        updateChannelList { it.copy(scrollRequestId = it.scrollRequestId + 1) }
    }

    internal fun confirmPasswordGroup(index: Int) {
        updateChannelList { it.copy(confirmedPasswordGroups = it.confirmedPasswordGroups + index) }
    }

    internal var pendingSourceIndex = 0

    internal fun consumePendingSourceIndex(): Int {
        val index = pendingSourceIndex
        pendingSourceIndex = 0
        return index
    }

    internal fun currentSourceIndex(): Int = _state.value.channelList.playingSourceIndex

    internal fun channelGroups(): List<LiveChannelGroup> = channelGroups

    private var channelGroups: List<LiveChannelGroup> = emptyList()

    private var settingGroups: List<LiveSettingGroup> = emptyList()

    internal fun settingGroups(): List<LiveSettingGroup> = settingGroups

    internal fun updateSettingGroups(groups: List<LiveSettingGroup>) {
        settingGroups = groups.map { group ->
            LiveSettingGroup().apply {
                groupIndex = group.groupIndex
                groupName = group.groupName
                liveSettingItems = group.liveSettingItems?.let { ArrayList(it) }
            }
        }
    }

    internal fun updateCurrentSourceItems(items: ArrayList<LiveSettingItem>) {
        settingGroups = settingGroups.map { group ->
            if (group.groupIndex == 0) {
                LiveSettingGroup().apply {
                    groupIndex = group.groupIndex
                    groupName = group.groupName
                    liveSettingItems = items
                }
            } else {
                group
            }
        }
    }

    internal fun updateChannelList(transform: (LiveChannelListUi) -> LiveChannelListUi) {
        _state.update { current ->
            val list = transform(current.channelList)
            val locked = LiveChannelRows.lockedGroups(channelGroups, list.confirmedPasswordGroups)
            val structureChanged = list.expandedGroups != current.channelList.expandedGroups ||
                locked != current.channelList.lockedGroups
            current.copy(
                channelList = if (structureChanged) {
                    list.copy(lockedGroups = locked, rows = LiveChannelRows.of(channelGroups, list.expandedGroups, locked))
                } else {
                    list.copy(lockedGroups = locked)
                },
            )
        }
    }

    internal fun onChannelGroupsChanged(groups: List<LiveChannelGroup>) {
        channelGroups = groups
        _state.update { current ->
            val locked = LiveChannelRows.lockedGroups(channelGroups, current.channelList.confirmedPasswordGroups)
            current.copy(
                channelList = current.channelList.copy(
                    lockedGroups = locked,
                    rows = LiveChannelRows.of(channelGroups, current.channelList.expandedGroups, locked),
                ),
            )
        }
    }

    internal fun updateSettings(transform: (LiveSettingsUi) -> LiveSettingsUi) {
        _state.update { it.copy(settings = transform(it.settings)) }
    }

    private var settingsSource: LiveSettingsSource? = null

    internal fun attachSettingsSource(source: LiveSettingsSource) {
        settingsSource = source
    }

    internal fun onSettingsOpened() {
        refreshSettingsSnapshot()
        _state.update { it.copy(settings = it.settings.copy(sheetVisible = true)) }
    }

    internal fun onSettingsInputsChanged() {
        if (!_state.value.settings.sheetVisible) return
        refreshSettingsSnapshot()
    }

    internal fun onSettingRemoved(itemIndex: Int, host: Host) {
        host.removeConfigHistory(itemIndex)
        refreshSettingsSnapshot()
    }

    private fun refreshSettingsSnapshot() {
        val source = settingsSource ?: return
        val groups = LiveSettingsSnapshot.of(source, _state.value.channelList.playingChannel, currentSourceIndex())
        _state.update { it.copy(settings = it.settings.copy(groups = groups)) }
    }

    private fun str(resId: Int, vararg args: Any): String {
        val context = AppContextHolder.context() ?: return ""
        return LanguageManager.localized(context).getString(resId, *args)
    }

    internal interface Host {
        fun currentChannelItem(): LiveChannelItem?

        fun currentPlayerScale(): Int

        fun currentPlayerType(): Int

        fun replayCurrentChannel()

        fun applyPlayerScale(position: Int)

        fun applyPlayerType(position: Int)

        fun releasePlayerKernel()

        fun refreshChannelListAndPlay(channelName: String?, sourceIndex: Int)

        fun setEmptyChannelList(releasePlayer: Boolean)

        fun removeConfigHistory(itemIndex: Int)

        fun toast(msg: String)

        fun isFinishing(): Boolean
    }

    private var liveConfigRequestId = 0

    fun onSettingClicked(groupIndex: Int, position: Int, host: Host) {
        if (groupIndex in 0..2 && host.currentChannelItem() == null) {
            host.toast(str(R.string.live_please_select_channel))
            return
        }
        when (groupIndex) {
            0 -> {
                val item = host.currentChannelItem() ?: return
                if (position < 0 || position >= item.sourceNum || position == currentSourceIndex()) return
                updateSourceIndex(position)
                host.replayCurrentChannel()
            }
            1 -> {
                if (position == host.currentPlayerScale()) return
                host.applyPlayerScale(position)
            }
            2 -> {
                if (position == host.currentPlayerType()) return
                host.applyPlayerType(position)
            }
            3 -> {
                if (position == LiveSettingsStore.current.connectTimeoutIndex) return
                LiveSettingsStore.setConnectTimeoutIndex(position)
            }
            4 -> {
                when (position) {
                    0 -> LiveSettingsStore.setShowTime(!LiveSettingsStore.current.showTime)
                    1 -> LiveSettingsStore.setShowNetSpeed(!LiveSettingsStore.current.showNetSpeed)
                    2 -> LiveSettingsStore.setChannelReverse(!LiveSettingsStore.current.channelReverse)
                    3 -> LiveSettingsStore.setCrossGroup(!LiveSettingsStore.current.crossGroup)
                }
            }
            5 -> {
                if (position == ApiConfig.liveGroupIndex) return
                val currentChannelName = preferredRefreshChannelName(host)
                val currentSourceIndex = preferredRefreshSourceIndex(host)
                val liveGroups = LiveSettingsStore.current.groupList
                if (position >= liveGroups.size()) return
                liveConfigRequestId++
                val livesOBJ = liveGroups.get(position).asJsonObject
                ApiConfig.liveGroupIndex = position
                ApiConfig.get().loadLiveApi(livesOBJ)
                if (ApiConfig.get().channelGroupList.isEmpty()) {
                    host.releasePlayerKernel()
                    host.setEmptyChannelList(false)
                    return
                }
                host.refreshChannelListAndPlay(currentChannelName, currentSourceIndex)
            }
            6 -> {
                val target: String
                if (position == 0) {
                    if (ApiConfig.isLiveFollowVod()) return
                    target = ""
                } else {
                    target = ApiConfig.get().liveApiHistoryUrl(position)
                    if (target.isEmpty() || target == KV.get(KVKeys.LIVE_API_URL, "")) return
                }
                val configChannelName = preferredRefreshChannelName(host)
                val configSourceIndex = preferredRefreshSourceIndex(host)
                val requestId = ++liveConfigRequestId
                if (target.isNotEmpty() && BootGuard.isDisabledSource(target)) {
                    host.toast(str(R.string.live_source_auto_disabled))
                    return
                }
                ConfigRepository.switchLiveSource(target)
                ApiConfig.get().refreshLiveApiHistoryItems()
                viewModelScope.launch {
                    val error = ApiConfig.get().loadLiveConfig(false)
                    if (requestId != liveConfigRequestId || host.isFinishing()) return@launch
                    if (error == null) {
                        host.refreshChannelListAndPlay(configChannelName, configSourceIndex)
                    } else {
                        host.releasePlayerKernel()
                        ApiConfig.get().refreshLiveApiHistoryItems()
                        host.setEmptyChannelList(false)
                        host.toast(error)
                    }
                }
            }
        }
        refreshSettingsSnapshot()
    }

    private fun preferredRefreshChannelName(host: Host): String? {
        host.currentChannelItem()?.let { return it.channelName }
        return KV.get(KVKeys.LIVE_CHANNEL, "")
    }

    private fun preferredRefreshSourceIndex(host: Host): Int {
        if (host.currentChannelItem() != null) return currentSourceIndex()
        return -1
    }
}
