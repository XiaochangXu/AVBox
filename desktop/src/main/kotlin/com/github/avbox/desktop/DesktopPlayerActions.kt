package com.github.avbox.desktop

import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.player.state.DanmuSearchSheetState
import com.github.avbox.osc.player.state.DanmuSettingSheetState
import com.github.avbox.osc.player.state.PlayerActions
import com.github.avbox.osc.player.state.SelectDialogState
import com.github.avbox.osc.util.AppLog
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.FilenameFilter
import java.time.LocalTime
import java.util.Locale
import javax.swing.SwingUtilities

internal class DesktopPlayerActions(
    private val ui: DesktopPlayerUi,
    private val subtitleController: DesktopSubtitleController,
    private val session: () -> DesktopPlaybackSession?,
    private val onToggleFullscreen: () -> Unit,
    private val onCloseWindow: () -> Unit,
) : PlayerActions, DesktopSubtitleSheetHost {

    private val state get() = ui.state

    private fun keepAlive() {
        ui.interactionTick++
    }

    private fun tip(message: String) {
        ui.showTip(message, false)
        keepAlive()
    }

    private fun unsupported(name: String) {
        tip("桌面暂不支持$name")
    }

    private fun seekToPosition(target: Long, showHint: Boolean = false) {
        val duration = state.duration
        val bounded = if (duration > 0) target.coerceIn(0, duration.toLong()) else target.coerceAtLeast(0)
        if (showHint) ui.showSeekHint(ui.positionMs, bounded)
        session()?.seekTo(bounded)
        state.updatePosition(bounded.toInt())
        ui.positionMs = bounded
    }

    private fun openAudioDialog() {
        val active = session() ?: return
        val tracks = active.audioTracks()
        if (tracks.isEmpty()) {
            tip("当前没有可选音轨")
            return
        }
        val items = tracks.mapIndexed { index, track -> active.trackLabel(track, index + 1) }
        val selected = tracks.indexOfFirst { it.selected }
        state.openSelectDialog(
            SelectDialogState("切换音轨", items, selected, onSelected = { index ->
                val track = tracks.getOrNull(index)
                if (track != null) {
                    active.selectAudioTrack(track.id)
                    tip(active.trackLabel(track, index + 1))
                }
            }),
        )
    }

    private fun openVideoDialog() {
        val active = session() ?: return
        val tracks = active.videoTracks()
        if (tracks.isEmpty()) {
            tip("当前没有可选视频轨")
            return
        }
        val items = tracks.mapIndexed { index, track -> active.trackLabel(track, index + 1) }
        val selected = tracks.indexOfFirst { it.selected }
        state.openSelectDialog(
            SelectDialogState("切换视轨", items, selected, onSelected = { index ->
                val track = tracks.getOrNull(index)
                if (track != null) {
                    active.selectVideoTrack(track.id)
                    tip(active.trackLabel(track, index + 1))
                }
            }),
        )
    }

    private fun openInternalSubtitleDialog() {
        val active = session() ?: return
        val tracks = active.subtitleTracks()
        if (tracks.isEmpty()) {
            tip("当前没有内嵌字幕")
            return
        }
        val items = tracks.mapIndexed { index, track -> active.trackLabel(track, index + 1) }
        val selected = tracks.indexOfFirst { it.selected }
        state.openSelectDialog(
            SelectDialogState("内嵌字幕", items, selected, onSelected = { index ->
                val track = tracks.getOrNull(index)
                if (track != null) {
                    active.selectSubtitleTrack(track.id)
                    tip(active.trackLabel(track, index + 1))
                }
            }),
        )
    }

    private fun pickLocalSubtitle() {
        SwingUtilities.invokeLater {
            try {
                val dialog = FileDialog(null as Frame?, "选择字幕文件", FileDialog.LOAD)
                dialog.filenameFilter = FilenameFilter { _, name ->
                    SUBTITLE_SUFFIXES.any { name.lowercase(Locale.ROOT).endsWith(it) }
                }
                dialog.isVisible = true
                val directory = dialog.directory
                val name = dialog.file
                if (directory != null && name != null) {
                    val file = File(directory, name)
                    if (file.isFile) session()?.setSubtitleFile(file.absolutePath)
                }
            } catch (th: Throwable) {
                tip("字幕文件选择失败")
            }
        }
    }

    private fun openDanmuSearch() {
        state.openDanmuSearchSheet(
            DanmuSearchSheetState(
                episode = ui.episode,
                searchWord = state.title,
                onLoad = { danmu ->
                    state.dismissDanmuSearchSheet()
                    val active = session()
                    when {
                        danmu.isBlank() -> tip("未获取到弹幕内容")
                        active == null -> tip("播放器未就绪")
                        !DanmuSettingsStore.current.open -> tip("弹幕已关闭")
                        else -> {
                            ui.danmuSessionOpen = true
                            state.updateDanmuOpen(true)
                            active.loadDanmaku(danmu, "search")
                            keepAlive()
                        }
                    }
                },
            ),
        )
    }

    private fun openDanmuSettings() {
        state.openDanmuSettingSheet(
            DanmuSettingSheetState(
                onOpenSearch = {
                    state.dismissDanmuSettingSheet()
                    openDanmuSearch()
                },
                settings = { DanmuSettingsStore.current.toDesktopUi() },
                actions = desktopDanmuSettingsActions(),
                onReset = {
                    DanmuSettingsStore.reset()
                    ui.danmuSessionOpen = true
                    state.updateDanmuOpen(DanmuSettingsStore.current.open)
                },
                onSettingsApplied = {
                    state.updateDanmuOpen(DanmuSettingsStore.current.open)
                },
            ),
        )
    }

    private var lastDecoder: String? = null

    private fun toggleInfoOsd() {
        val visible = !state.infoOsdVisible
        state.updateInfoOsdVisible(visible)
        if (visible) fillInfoOsd()
    }

    private fun fillInfoOsd() {
        val decoder = currentDecoder()
        lastDecoder = decoder
        state.updateInfoOsdLeft(
            listOf(
                "标题" to state.title,
                "集数" to ui.episode,
            ),
        )
        state.updateInfoOsdRight(
            listOf(
                "分辨率" to state.videoSize,
                "解码器" to decoder,
                "清晰度" to state.videoQuality.ifBlank { "-" },
                "速度" to formatSpeed(ui.speed),
                "音量" to "${ui.volume}%",
            ),
        )
        state.updateInfoOsdFooter(null)
    }

    private fun currentDecoder(): String = session()?.hwdecCurrent().orEmpty().ifBlank { "-" }

    private fun refreshInfoOsdDecoder() {
        if (!state.infoOsdVisible) return
        if (currentDecoder() == lastDecoder) return
        fillInfoOsd()
    }

    override fun toggleControls() {
        ui.controlsVisible = !ui.controlsVisible
        keepAlive()
    }

    override fun keepControlsAlive() {
        keepAlive()
    }

    override fun onNextClicked() {
        playAdjacentEpisode(forward = true)
    }

    override fun onPreClicked() {
        playAdjacentEpisode(forward = false)
    }

    private fun playAdjacentEpisode(forward: Boolean) {
        val info = state.sessionVod
        val episodes = info?.seriesMap?.get(info.playFlag)
        if (info == null || episodes == null) {
            tip(if (forward) "已经是最后一集了!" else "已经是第一集了!")
            return
        }
        val target = if (forward) info.playIndex + 1 else info.playIndex - 1
        if (target !in episodes.indices) {
            tip(if (forward) "已经是最后一集了!" else "已经是第一集了!")
            return
        }
        AppLog.i("echo-adjacent-episode: from=${info.playIndex} to=$target")
        session()?.playEpisode(target)
        keepAlive()
    }

    override fun onPlayPauseClicked() {
        session()?.togglePause()
        keepAlive()
    }

    override fun onScaleClicked() {
        unsupported("画面比例切换")
    }

    override fun onScaleLongClicked() {
        unsupported("画面比例切换")
    }

    override fun onSpeedClicked() {
        session()?.cycleSpeed()
        keepAlive()
    }

    override fun onSpeedLongClicked() {
        session()?.setSpeed(1f)
        keepAlive()
    }

    override fun onPlayerClicked() {
        unsupported("解码方式切换")
    }

    override fun onPlayerLongClicked() {
        unsupported("解码方式切换")
    }

    override fun onTimeStartClicked() {
        session()?.markSkipStart()
        ui.requestParams()
        keepAlive()
    }

    override fun onTimeStartLongClicked() {
        session()?.clearSkipStart()
        ui.requestParams()
        keepAlive()
    }

    override fun onTimeEndClicked() {
        session()?.markSkipEnd()
        ui.requestParams()
        keepAlive()
    }

    override fun onTimeEndLongClicked() {
        session()?.clearSkipEnd()
        ui.requestParams()
        keepAlive()
    }

    override fun onTimeResetClicked() {
        session()?.resetSkipMarks()
        ui.requestParams()
        keepAlive()
    }

    override fun onEpisodeClicked() {
        val vod = DesktopPlayer.playingVod()
        val count = vod?.seriesMap?.get(vod.playFlag)?.size ?: 0
        if (count <= 1) {
            tip("当前没有其他选集")
            return
        }
        DesktopPlayer.setEpisodeSheetOpen(true)
        keepAlive()
    }

    override fun onCastClicked() {
        unsupported("投屏")
    }

    override fun onSubtitleClicked() {
        ui.subtitlePanel.sheetOpen = true
        keepAlive()
    }

    override fun onAudioTrackClicked() {
        openAudioDialog()
    }

    override fun onVideoTrackClicked() {
        openVideoDialog()
    }

    override fun onDanmuSettingClicked() {
        openDanmuSettings()
    }

    override fun onDanmuSettingLongClicked() {
        if (!DanmuSettingsStore.current.open) {
            tip("弹幕已关闭，请先在设置中开启")
            return
        }
        if (ui.danmuSessionOpen) {
            ui.danmuSessionOpen = false
            state.updateDanmuOpen(false)
            tip("弹幕已临时关闭")
        } else {
            ui.danmuSessionOpen = true
            state.updateDanmuOpen(true)
            session()?.resumeDanmaku()
            tip("弹幕已开启")
        }
    }

    override fun onDanmuSearchClicked() {
        openDanmuSearch()
    }

    override fun onDanmuSearchLongClicked() {
        openDanmuSearch()
    }

    override fun onRotateClicked() {
        onToggleFullscreen()
    }

    override fun onParamsClicked() {
        ui.requestParams()
        keepAlive()
    }

    override fun onInfoOsdClicked() {
        toggleInfoOsd()
        keepAlive()
    }

    override fun onBackClicked() {
        if (ui.fullscreen) onToggleFullscreen() else onCloseWindow()
    }

    override fun onLockClicked() {
        state.updateLocked(!state.locked)
        keepAlive()
    }

    override fun onParseSelected(position: Int) {
        unsupported("解析线路切换")
    }

    override fun onSeekStarted() {
        state.updateDragging(true)
        keepAlive()
    }

    override fun onSeekPreview(progress: Int) {
        val duration = state.duration
        if (duration <= 0) return
        state.updateSeekPreviewPositionMs(progress.toLong() * duration / SEEK_MAX)
    }

    override fun onSeekFinished(progress: Int) {
        val duration = state.duration
        if (duration > 0) {
            seekToPosition(progress.toLong() * duration / SEEK_MAX)
        }
        state.updateDragging(false)
        keepAlive()
    }

    override fun onSeekCancelled() {
        state.updateDragging(false)
    }

    override fun onSeekStep(dir: Int) {
        seekToPosition(ui.positionMs + dir * SEEK_STEP_MS, showHint = true)
        keepAlive()
    }

    override fun onSeekRelative(deltaMs: Long) {
        seekToPosition(ui.positionMs + deltaMs, showHint = true)
        keepAlive()
    }

    override fun refreshSystemInfo() {
        val now = LocalTime.now()
        state.updateSysTime(String.format(Locale.US, "%02d:%02d", now.hour, now.minute))
        refreshInfoOsdDecoder()
    }

    override fun hideSeekHint() {
        state.updateSeekHintVisible(false)
    }

    override fun hideSlideHint() {
        state.updateSlideHintVisible(false)
    }

    override fun onSheetClose() {
        closeSheetNow()
        keepAlive()
    }

    override fun onSheetDismissReady(dismiss: () -> Unit) {
        ui.subtitlePanel.sheetDismiss = dismiss
    }

    override fun onSheetSelectInternal() {
        closeSheetNow()
        openInternalSubtitleDialog()
        keepAlive()
    }

    override fun onSheetSelectLocal() {
        closeSheetNow()
        pickLocalSubtitle()
        keepAlive()
    }

    override fun onSheetSelectRemote() {
        closeSheetNow()
        subtitleController.open(state.title)
        keepAlive()
    }

    private fun closeSheetNow() {
        ui.subtitlePanel.sheetOpen = false
        ui.subtitlePanel.sheetDismiss = null
    }

    override fun onSheetApplyStyle() {
        session()?.applySubtitleStyle()
        keepAlive()
    }

    private companion object {

        private const val SEEK_MAX = 1000L

        private const val SEEK_STEP_MS = 10_000L

        private val SUBTITLE_SUFFIXES = arrayOf(".srt", ".ass", ".stl", ".ttml", ".vtt")
    }
}
