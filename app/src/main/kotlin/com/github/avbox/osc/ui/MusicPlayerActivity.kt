package com.github.avbox.osc.ui

import androidx.activity.viewModels
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.ComposeView
import com.github.avbox.osc.ui.platform.PlatformToast
import com.github.avbox.osc.R
import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.player.KernelConfigApplier
import com.github.avbox.osc.player.thirdparty.ExternalPlayerLauncher
import com.github.avbox.osc.ui.base.BaseActivity
import com.github.avbox.osc.ui.components.SheetHostScaffold
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.bean.CastVideo
import com.github.avbox.osc.player.PlayerKernelView
import com.github.avbox.osc.player.PlaybackController
import com.github.avbox.osc.player.PlaybackEngine
import com.github.avbox.osc.player.PlaybackHostApi
import com.github.avbox.osc.player.PlaybackPage
import com.github.avbox.osc.player.PlaybackService
import com.github.avbox.osc.player.PlaybackSession
import com.github.avbox.osc.player.PlaybackViewBridge
import com.github.avbox.osc.player.engine.MediaSources
import com.github.avbox.osc.player.state.CastSheetState
import com.github.avbox.osc.player.usecase.WebParseUseCase
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.ui.music.MusicLrc
import com.github.avbox.osc.ui.music.MusicPlayerScreen
import com.github.avbox.osc.ui.music.MusicPlayerState
import com.github.avbox.osc.ui.settings.AppThemeHost
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.PermissionHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.github.avbox.osc.player.host.EngineTextureRenderViewFactory

private const val POSITION_TICK_MS = 400L

class MusicPlayerActivity : BaseActivity(), PlaybackPage {

    companion object {
        private const val EXTRA_HISTORY_SOURCE_KEY = "historySourceKey"

        fun start(context: Context, historySourceKey: String? = null) {
            context.startActivity(
                Intent(context, MusicPlayerActivity::class.java)
                    .putExtra(EXTRA_HISTORY_SOURCE_KEY, historySourceKey),
            )
        }
    }

    private lateinit var engine: PlaybackEngine
    private lateinit var controller: PlaybackController
    private lateinit var player: PlayerKernelView
    private lateinit var renderSlot: FrameLayout
    private lateinit var bridge: MusicPageBridge
    private lateinit var host: MusicHost

    private val dataViewModel: MusicPlayerViewModel by viewModels()

    private val ui: MusicPlayerState get() = dataViewModel.ui
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var positionJob: Job? = null

    private lateinit var vod: VodInfo
    private var sourceKey = ""
    private var historySourceKey = ""
    private var ready = false
    private var isoBailed = false
    private var lifecyclePaused = false
    private var lyricJob: Job? = null

    override fun shouldRefreshAutoSize(): Boolean = true

    override fun hideSysBar() {}

    override fun init() {
        engine = PlaybackService.engine(this)
        controller = engine.controller()
        player = engine.player()
        vod = controller.vod() ?: run {
            controller.setMusicAudioOnly(false)
            finish()
            return
        }
        if (isIsoSession()) {
            controller.setMusicAudioOnly(false)
            PlatformToast.show(getString(R.string.player_iso_music_unsupported))
            finish()
            return
        }
        sourceKey = controller.sourceKey().orEmpty()
        historySourceKey = intent?.getStringExtra(EXTRA_HISTORY_SOURCE_KEY)
            ?.takeIf { it.isNotEmpty() }
            ?: sourceKey
        enableTransparentEdgeToEdge()
        renderSlot = FrameLayout(this)
        addContentView(renderSlot, ViewGroup.LayoutParams(1, 1))
        bridge = MusicPageBridge(this, engine.headlessBridge())
        host = MusicHost()
        engine.attach(this)
        scope.launch(Dispatchers.Main.immediate) {
            player.playStateFlow.collect { playState -> onPlayStateChanged(playState) }
        }
        scope.launch(Dispatchers.Main.immediate) {
            controller.selection.collect { controller.vod()?.let { vod = it } }
        }
        findViewById<ComposeView>(R.id.compose_view).setContent {
            AppThemeHost {
                SheetHostScaffold {
                    MusicPlayerScreen(
                        state = ui,
                        onTogglePlay = { togglePlay() },
                        onPrevious = { host.playPrevious() },
                        onNext = { host.playNext(false) },
                        onSeek = { seekTo(it) },
                        onSelectQueue = { playAt(it, false) },
                        onCyclePlayMode = { cyclePlayMode() },
                        onToggleCollect = { toggleCollect() },
                        onCast = { showCast() },
                    )
                }
            }
        }
        dataViewModel.initPlayMode()
        dataViewModel.refreshCollected(sourceKey, vod.id)
        refreshMeta()
        syncLyric()
        controller.setMusicAudioOnly(true)
        ready = true
        startPositionTick()
    }

    override fun renderSlot(): ViewGroup = renderSlot

    override fun viewBridge(): PlaybackViewBridge = bridge

    override fun isAudioOnlyPage(): Boolean = true

    override fun onServiceStopped() {
        stopPositionTick()
        dataViewModel.clearTip()
    }

    override fun onResume() {
        super.onResume()
        if (!ready) return
        AppLog.i("echo-music page onResume lifecyclePaused=$lifecyclePaused playing=${player.isPlaying} audioOnly=${controller.isConfirmedAudioOnly()}")
        controller.setMusicAudioOnly(true)
        host.hostResume()
        startPositionTick()
    }

    override fun onPause() {
        if (ready) {
            AppLog.i("echo-music page onPause lifecyclePaused=$lifecyclePaused playing=${player.isPlaying} audioOnly=${controller.isConfirmedAudioOnly()}")
            host.hostPause()
            stopPositionTick()
        }
        super.onPause()
    }

    override fun onDestroy() {
        stopPositionTick()
        scope.cancel()
        lyricJob = null
        if (ready || engine.attachedPage() === this) {
            dataViewModel.clearTip()
            syncHistory()
            controller.setMusicAudioOnly(false)
            if (isoBailed) {
                engine.detachForHandover(this)
            } else {
                engine.detach(this)
            }
            controller.stopLoadWebView(true)
        }
        super.onDestroy()
    }

    private fun startPositionTick() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (true) {
                val state = player.playState
                dataViewModel.applyTick(
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    durationMs = player.duration.coerceAtLeast(0L),
                    buffering = state == PlayState.PREPARING || state == PlayState.BUFFERING,
                    playing = player.isPlaying,
                )
                delay(POSITION_TICK_MS)
            }
        }
    }

    private fun stopPositionTick() {
        positionJob?.cancel()
        positionJob = null
    }

    private fun onPlayStateChanged(playState: PlayState) {
        if (playState == PlayState.PREPARING
            || playState == PlayState.PREPARED
            || playState == PlayState.PLAYING
        ) {
            if (isIsoSession()) {
                bailIsoSession()
                return
            }
        }
        dataViewModel.applyPlayState(playState, player.duration.coerceAtLeast(0L))
        if (playState == PlayState.COMPLETED) onSongCompleted()
        if (playState == PlayState.PREPARING
            || playState == PlayState.PREPARED
            || playState == PlayState.PLAYING
        ) {
            refreshMeta()
            syncLyric()
        }
    }

    private fun isIsoSession(): Boolean =
        MediaSources.isoHeaders(controller.webHeaderMap()) || controller.isIsoEscalated()

    private fun bailIsoSession() {
        if (isoBailed) return
        isoBailed = true
        AppLog.i("echo-iso-music-bail")
        controller.setMusicAudioOnly(false)
        PlatformToast.show(getString(R.string.player_iso_music_unsupported))
        finish()
    }

    private fun togglePlay() {
        if (player.isPlaying) player.pause() else player.start()
        dataViewModel.setPlaying(player.isPlaying)
        controller.updateMusicSession()
    }

    private fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
        player.saveCurrentProgress()
        dataViewModel.setPosition(positionMs.coerceAtLeast(0L))
        controller.updateMusicSession()
    }

    private fun queueList(): List<VodInfo.VodSeries> =
        vod.seriesMap?.get(vod.playFlag).orEmpty()

    private fun playAt(index: Int, removeProgress: Boolean) {
        val list = queueList()
        if (index < 0 || index >= list.size || index == vod.playIndex) return
        controller.beginSwitchPlayback()
        if (removeProgress) {
            controller.progressKey()?.let { dataViewModel.clearWatchProgress(controller.progressOwner(), it) }
        }
        controller.updateSelection(vod.playFlag, index)
        controller.vod()?.let { vod = it }
        controller.clearTriedLines()
        controller.setReusePlayerOnSwitch(true)
        engine.play(false)
        dataViewModel.setQueueIndex(index)
        refreshMeta()
        syncHistory()
    }

    private fun syncHistory() {
        dataViewModel.syncHistory(historySourceKey, vod)
    }

    private fun onSongCompleted() {
        when (val action = dataViewModel.songCompletedAction(vod.playIndex, queueList().size)) {
            SongAction.None -> {}
            SongAction.Replay -> replayCurrent()
            is SongAction.Play -> playAt(action.index, action.removeProgress)
        }
    }

    private fun replayCurrent() {
        controller.beginSwitchPlayback()
        controller.progressKey()?.let { dataViewModel.clearWatchProgress(controller.progressOwner(), it) }
        controller.clearTriedLines()
        controller.setReusePlayerOnSwitch(true)
        engine.play(true)
    }

    private fun cyclePlayMode() {
        dataViewModel.cyclePlayMode()
    }

    private fun toggleCollect() {
        dataViewModel.toggleCollect(sourceKey, vod)
    }

    private fun showCast() {
        val url = controller.webPlayUrl()
        if (url.isNullOrEmpty()) {
            PlatformToast.show(getString(R.string.toast_no_cast_url))
            return
        }
        val title = listOf(ui.title, ui.subtitle)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .ifBlank { "TVBox" }
        val headers = controller.webHeaderMap()?.let { HashMap(it) }
        ui.openCastSheet(CastSheetState(
            CastVideo(
                controller.getCastUrl(url) ?: url,
                title,
                headers,
                player.currentPosition.coerceAtLeast(0L),
            ),
            onCastSuccess = {
                player.pauseForCast()
                controller.updateMusicSession()
            },
        ))
    }

    private fun refreshMeta() {
        val series = vod.seriesMap?.get(vod.playFlag)?.getOrNull(vod.playIndex)
        dataViewModel.applyMeta(
            title = vod.name.orEmpty().ifBlank { getString(R.string.music_default_name) },
            subtitle = series?.name?.takeIf { it.isNotBlank() }.orEmpty(),
            sourceName = ApiConfig.get().getSource(sourceKey)?.name.orEmpty(),
            artwork = listOfNotNull(
                controller.currentArtwork()?.takeIf { it.isNotBlank() },
                controller.playArtwork()?.takeIf { it.isNotBlank() },
                vod.pic?.takeIf { it.isNotBlank() },
            ).firstOrNull().orEmpty(),
            queue = queueList().map { it.name.orEmpty() },
            queueIndex = vod.playIndex,
            seedKey = vod.id.orEmpty() + "#" + vod.playIndex,
        )
    }

    private fun syncLyric() {
        val source = controller.playLyric()
        if (source.isNullOrBlank()) {
            dataViewModel.clearLyric()
            return
        }
        if (!dataViewModel.beginLyric(source)) return
        lyricJob?.cancel()
        lyricJob = scope.launch {
            val lines = try {
                MusicLrc.load(source)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AppLog.i("echo-music lyric parse failed: $e")
                emptyList()
            }
            AppLog.i("echo-music lyric parsed: ${lines.size} lines")
            dataViewModel.applyLyric(source, lines)
        }
    }

    private fun applyPlayerConfig() {
        val cfg = controller.playerCfg() ?: return
        KernelConfigApplier.applyConfig(player, cfg)
    }

    private fun startPlayback(url: String, headers: HashMap<String, String>?, forceExoPlayer: Boolean) {
        dataViewModel.clearTip()
        controller.startVideoPlayback(
            player,
            url,
            headers,
            forceExoPlayer,
            releaseKernel = { engine.releasePlayer() },
            trackMemoryKey = "",
            renderRebuildGuard = { !controller.isConfirmedAudioOnly() },
            startLineTimeoutIso = false,
        )
    }

    private inner class MusicHost : PlaybackHostApi {

        override fun setData(session: PlaybackSession) {
            engine.setData(session)
        }

        override fun play(reset: Boolean) {
            engine.play(reset)
        }

        override fun playNext(rmProgress: Boolean) {
            playAt(vod.playIndex + 1, rmProgress)
        }

        override fun playPrevious() {
            playAt(vod.playIndex - 1, false)
        }

        override fun selectQuality(position: Int): Boolean = controller.selectQuality(position)

        override fun setPreviewMode(previewMode: Boolean) {}

        override fun toggleControllerControls() {}

        override fun onBackPressed(): Boolean = false

        override fun setExitingPreview(exitingPreview: Boolean) {}

        override fun setPlayTitle(show: Boolean) {}

        override fun stopForSourceSwitch(tip: String) {
            controller.markStoppedForSourceSwitch()
            controller.stopMusicSessionForFailedPlayback()
        }

        override fun clearSourceSwitchTip() {}

        override fun showCast() {}

        override fun onLocalSubtitlePicked(uri: String) {}

        override fun hostResume() {
            engine.consumeServiceLostKeep(true)
            if (lifecyclePaused) {
                lifecyclePaused = false
                controller.setMusicLifecyclePaused(false)
                player.resume()
            }
        }

        override fun hostPause() {
            if (!controller.isConfirmedAudioOnly()) {
                lifecyclePaused = player.isPlaying
                controller.setMusicLifecyclePaused(lifecyclePaused)
                AppLog.i("echo-music hostPause -> pause player (lifecyclePaused=$lifecyclePaused)")
                player.pause()
            }
        }

        override fun hostDestroy() {}

        override fun resumeFromMediaSession() {
            player.start()
            controller.updateMusicSession()
        }

        override fun pauseFromMediaSession() {
            player.pause()
            controller.updateMusicSession()
        }

        override fun stopFromMediaSession() {
            player.pause()
            controller.stopMusicSession()
        }

        override fun seekFromMediaSession(position: Long) {
            player.seekTo(position)
            controller.updateMusicSession()
        }
    }

    private class MusicPageBridge(
        private val activity: MusicPlayerActivity,
        private val base: PlaybackViewBridge,
    ) : PlaybackViewBridge by base {

        private val main = Handler(Looper.getMainLooper())
        private val webParse = WebParseUseCase()

        override fun isPageAlive(): Boolean = !activity.isFinishing && !activity.isDestroyed

        override fun runOnUi(action: Runnable) {
            main.post { if (isPageAlive()) action.run() }
        }

        override fun context(): Context = activity

        override fun playbackHost(): PlaybackHostApi = activity.host

        override fun toast(text: CharSequence) {
            if (isPageAlive()) PlatformToast.show(text)
        }

        override fun showTip(msg: String, loading: Boolean, error: Boolean) {
            activity.dataViewModel.setTip(msg.orEmpty(), loading, error)
        }

        override fun hideTipOnUiThread() {
            main.post { activity.dataViewModel.clearTip() }
        }

        override fun showErrorWithRetry(err: String, finish: Boolean) {
            activity.dataViewModel.setTip(err.orEmpty(), false, true)
            toast(err)
        }

        override fun requestNotificationPermission() {
            PermissionHelper.requestNotificationIfNeeded(activity)
        }

        override fun setArtwork(url: String) {
            activity.dataViewModel.setArtwork(url)
        }

        override fun clearArtwork() {
            activity.dataViewModel.setArtwork("")
        }

        override fun clearLyric() {
            activity.dataViewModel.clearLyric()
        }

        override fun onNewPlayStarted(sameContent: Boolean) {
            activity.refreshMeta()
        }

        override fun applyPlayerConfigToView() {
            activity.applyPlayerConfig()
        }

        override fun startVideoPlayback(
            url: String,
            headers: HashMap<String, String>?,
            forceExoPlayer: Boolean,
        ) {
            activity.startPlayback(url, headers, forceExoPlayer)
        }

        override fun useTextureRenderForAudio() {
            activity.player.setRenderViewFactory(EngineTextureRenderViewFactory.create())
        }

        override fun newSniffWebView(): WebView = WebView(activity)

        override fun attachSniffWebView(webView: WebView) {
            if (!isPageAlive()) return
            activity.addContentView(webView, ViewGroup.LayoutParams(1, 1))
        }

        override fun evaluateScript(url: String, webView: WebView?) {
            webParse.evaluateScript(activity.controller.sourceBean(), url, webView)
        }

        override fun playExternalPlayer(
            playerType: Int,
            url: String,
            title: String,
            subtitle: String?,
            headers: HashMap<String, String>?,
            progress: Long,
        ): Boolean {
            if (!isPageAlive()) return false
            return ExternalPlayerLauncher.launch(playerType, activity, url, title, subtitle.orEmpty(), headers, progress)
        }
    }
}
