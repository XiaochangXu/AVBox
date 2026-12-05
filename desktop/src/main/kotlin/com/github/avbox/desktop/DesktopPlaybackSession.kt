package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.state.NearEndRules
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.swing.SwingUtilities

internal class DesktopPlaybackSession(
    internal val ui: DesktopPlayerUi,
    private val queries: SourceQueries,
    internal val scope: CoroutineScope,
    private val directVideo: Boolean = false,
    private val videoHwnd: () -> com.sun.jna.Pointer? = { null },
    private val videoLive: () -> Unit = {},
) : DesktopMpvKernel.Listener {

    private val danmu = DesktopDanmakuController(this)

    private val progress = DesktopProgressReporter(this)

    private val subtitles = DesktopSubtitleBridge(this)

    private val trackMemory = DesktopTrackBridge(this)

    private val resolver = DesktopPlayResolver(this)

    @Volatile
    internal var kernel: DesktopMpvKernel? = null

    @Volatile
    private var render: DesktopMpvRenderHost? = null

    @Volatile
    private var subscribed = false

    @Volatile
    internal var vod: VodInfo? = null

    @Volatile
    internal var liveMode = false

    @Volatile
    internal var sourceKey: String? = null

    @Volatile
    internal var playingUrl: String = ""

    @Volatile
    private var hardwareDecode = true

    @Volatile
    private var videoScale: DesktopVideoScale = DesktopVideoScale.current()

    private var resolvedKey: String? = null

    @Volatile
    private var prefsResolved = false

    @Volatile
    internal var progressKey: String? = null

    @Volatile
    private var skipKey: String? = null

    @Volatile
    private var videoLiveNotified = false

    @Volatile
    internal var awaitingLoad = false

    @Volatile
    internal var progressSuspended = false

    @Volatile
    private var loadStartedAt = 0L

    @Volatile
    private var loadFailedFast = false

    @Volatile
    internal var playGeneration = 0

    @Volatile
    internal var lastPositionMs = 0L

    @Volatile
    internal var playbackStartedAt = 0L

    @Volatile
    private var resumeRewound = false

    @Volatile
    private var lastUiBeatAt = 0L

    private val uiBeatEnabled: Boolean get() = desktopTraceEnabled

    @Volatile
    internal var seekIndicatorUntil = 0L

    @Volatile
    internal var seekIndicatorMinUntil = 0L

    @Volatile
    internal var playing = false

    @Volatile
    internal var skipEndHandled = false

    @Volatile
    private var interruptedEndKey = ""

    @Volatile
    private var interruptedEndCount = 0

    @Volatile
    private var interruptedEndPositionMs = 0L

    @Volatile
    internal var playWhenReady = true

    @Volatile
    private var awaitingResult = false

    @Volatile
    private var resolveTimeoutJob: kotlinx.coroutines.Job? = null

    @Volatile
    internal var loadTimeoutJob: kotlinx.coroutines.Job? = null

    @Volatile
    internal var loadCompleted = false

    private var pendingDanmaku = ""

    @Volatile
    private var surfaceWidth = 0

    @Volatile
    private var surfaceHeight = 0

    @Volatile
    private var lastVideoWidth = 0

    @Volatile
    private var lastVideoHeight = 0

    fun start() {
        if (subscribed) return
        subscribed = true
        scope.launch {
            queries.playResult.flow.collect { json -> handlePlayResult(json) }
        }
    }

    fun isCurrent(sourceKey: String?, vodId: String?): Boolean =
        this.sourceKey == sourceKey && vod?.id == vodId && vod != null

    fun play(sourceKey: String?, vod: VodInfo) {
        val series = vod.seriesMap?.get(vod.playFlag)?.getOrNull(vod.playIndex) ?: run {
            ui.showTip("没有可播放的选集", true)
            return
        }
        this.vod = vod
        this.liveMode = false
        this.sourceKey = sourceKey
        this.progressKey = progress.progressKey(sourceKey, vod, series)
        this.skipKey = progress.skipKey(sourceKey, vod)
        this.skipEndHandled = false
        this.progressSuspended = true
        this.videoLiveNotified = false
        this.playing = false
        this.loadCompleted = false
        this.pendingDanmaku = ""
        this.playingUrl = ""
        subtitles.resetPicked()
        trackMemory.resetPicked()
        this.awaitingLoad = true
        this.loadStartedAt = System.currentTimeMillis()
        this.loadFailedFast = false
        this.playGeneration++
        clearDanmaku()
        this.lastPositionMs = 0
        this.resumeRewound = false
        this.interruptedEndKey = ""
        this.interruptedEndCount = 0
        this.interruptedEndPositionMs = 0L
        progress.reset()
        DesktopPlayFailure.clear()
        ui.title = vod.name.orEmpty()
        ui.episode = series.name.orEmpty()
        ui.state.updateSessionVod(vod)
        ui.invalidateFrame()
        ui.videoSuspended = true
        ui.firstFrameReady = false
        ui.resolving = true
        ui.updatePlayState(PlayState.PREPARING)
        ui.clearTip()
        ui.showLoadingTip("正在获取播放信息")
        kernel?.stop()
        applyPrefsForContent()
        ui.paused = false
        ui.positionMs = 0L
        ui.durationMs = 0L
        ui.state.updatePosition(0)
        ui.state.updateDuration(0)
        ui.live = false
        playWhenReady = true
        KV.put(KVKeys.PLAYER_IS_LIVE, false)
        DesktopPlaybackPorts.updatePlayback(vod, true)
        PlaybackProgress.onEpisodeStart(vod)
        progressKey?.let { WatchProgressStore.onPlayStart(it) }
        val generation = playGeneration
        val key = progressKey
        val skipKeyAtPlay = skipKey
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        resolveTimeoutJob?.cancel()
        resolveTimeoutJob = scope.launch {
            kotlinx.coroutines.delay(RESOLVE_TIMEOUT_MS)
            if (generation == playGeneration && awaitingResult) {
                awaitingResult = false
                resolver.failPlay("解析播放地址超时")
            }
        }
        scope.launch {
            val saved = if (UiSettingsStore.current.incognito) 0L else progress.readSaved(key)
            if (generation != playGeneration) return@launch
            if (!ensureKernel(generation)) return@launch
            val skipStart = DesktopSkipMarks.startSeconds(skipKeyAtPlay) * 1000L
            val resume = maxOf(saved, skipStart)
            val knownDuration = WatchProgressStore.durationOf(progress.owner())
            val clamped = clampResumePosition(resume, knownDuration)
            lastPositionMs = if (clamped <= 0L) clampResumePosition(skipStart, knownDuration) else clamped
            AppLog.d(TAG, "echo-progress resume saved=$saved skip=$skipStart start=$lastPositionMs dur=$knownDuration")
            awaitingResult = true
            queries.getPlay(sourceKey, vod.playFlag, key, series.url, null)
        }
    }

    fun playLive(url: String, headers: Map<String, String>, title: String) {
        if (url.isEmpty()) return
        this.vod = null
        if (!liveMode) {
            resolvedKey = null
            prefsResolved = false
            applyDecode(DesktopContentPrefs.globalDecode())
        }
        this.liveMode = true
        this.sourceKey = null
        this.progressKey = null
        this.skipKey = null
        this.skipEndHandled = false
        this.playGeneration++
        this.lastPositionMs = 0
        this.resumeRewound = false
        progress.reset()
        this.awaitingResult = false
        this.playing = false
        this.loadCompleted = false
        this.awaitingLoad = true
        this.loadStartedAt = System.currentTimeMillis()
        this.loadFailedFast = false
        this.playingUrl = url
        clearDanmaku()
        resolveTimeoutJob?.cancel()
        resolveTimeoutJob = null
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        ui.title = title
        ui.episode = ""
        ui.live = true
        ui.state.updateSessionVod(null)
        ui.invalidateFrame()
        ui.videoSuspended = true
        ui.firstFrameReady = false
        ui.resolving = true
        ui.updatePlayState(PlayState.PREPARING)
        ui.clearTip()
        ui.paused = false
        ui.speed = 1f
        playWhenReady = true
        KV.put(KVKeys.PLAYER_IS_LIVE, true)
        DesktopPlaybackPorts.updatePlayback(null, false)
        val generation = playGeneration
        scope.launch {
            if (generation != playGeneration) return@launch
            if (!ensureKernel(generation)) return@launch
            val active = kernel ?: return@launch
            resolver.beginLoad(active, url, HashMap(headers))
        }
    }

    internal fun resetVideoLiveNotified() {
        videoLiveNotified = false
    }

    fun playEpisode(index: Int) {
        val info = vod ?: return
        val episodes = info.seriesMap?.get(info.playFlag) ?: return
        if (index !in episodes.indices || index == info.playIndex) return
        AppLog.i("echo-play-episode: from=${info.playIndex} to=$index")
        play(sourceKey, info.copy(playIndex = index))
    }

    fun loadDanmaku(raw: String, origin: String) {
        danmu.load(raw, origin)
    }

    private fun queueDanmaku(danmaku: String) {
        if (danmaku.isEmpty()) {
            pendingDanmaku = ""
            danmu.searchFallback()
            return
        }
        pendingDanmaku = danmaku
        if (loadCompleted) startPendingDanmaku()
    }

    private fun startPendingDanmaku() {
        val raw = pendingDanmaku
        if (raw.isEmpty()) return
        pendingDanmaku = ""
        loadDanmaku(raw, "source")
    }

    fun resumeDanmaku() {
        danmu.resume()
    }

    internal fun clearDanmaku() {
        danmu.clear()
    }

    /** node 源的 `getPlayInfo`：字段与 fongmi `NodePlayback.serializePlayInfo` 对齐。 */
    internal fun nodePlayInfo(): JSONObject {
        val info = vod
        val series = info?.seriesMap?.get(info.playFlag)?.getOrNull(info.playIndex)
        val request = DesktopNodePlay.current()
        val id = request?.second.orEmpty().ifEmpty { series?.url.orEmpty() }
        val flag = request?.first.orEmpty().ifEmpty { info?.playFlag.orEmpty() }
        return JSONObject()
            .put("title", ui.title)
            .put("episodeName", ui.episode)
            .put("fileName", fileNameOf(id.ifEmpty { playingUrl }))
            .put("flag", flag)
            .put("id", id)
            .put("url", playingUrl)
            .put("key", progressKey.orEmpty())
            .put("position", ui.positionMs)
            .put("duration", ui.durationMs)
    }

    private fun fileNameOf(value: String): String {
        if (value.isEmpty()) return ""
        val name = value.substringBefore('?').substringBefore('#').substringAfterLast('/')
        return name.ifEmpty { value }
    }

    fun updateSurfaceSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (surfaceWidth == width && surfaceHeight == height) return
        surfaceWidth = width
        surfaceHeight = height
        val snapshot = lastVideoWidth
        if (snapshot > 0 && lastVideoHeight > 0) {
            render?.requestSurface(width, height, snapshot, lastVideoHeight)
        }
    }

    fun setSpeed(speed: Float) {
        applySpeed(speed)
        DesktopContentPrefs.setSpeed(prefsKey(), speed)
    }

    internal fun currentDecodeHardware(): Boolean = hardwareDecode

    fun invalidatePrefs() {
        prefsResolved = false
    }

    fun setHwdec(enabled: Boolean) {
        if (hardwareDecode == enabled) return
        applyDecode(enabled)
        DesktopContentPrefs.setDecode(prefsKey(), enabled)
        AppLog.i("echo-desktop-hwdec enabled=$enabled live=$liveMode")
    }

    fun applyGlobalDecode(enabled: Boolean) {
        if (DesktopContentPrefs.hasDecode(prefsKey())) return
        applyDecode(enabled)
    }

    private fun prefsKey(): String? = DesktopContentPrefs.key(sourceKey ?: vod?.sourceKey, vod?.id)

    private fun applySpeed(speed: Float) {
        ui.speed = speed
        kernel?.setSpeed(speed)
    }

    private fun applyDecode(hardware: Boolean) {
        if (hardwareDecode != hardware) {
            hardwareDecode = hardware
            kernel?.setHwdec(hardware)
        }
        ui.hwdec = hardware
    }

    private fun applyPrefsForContent() {
        val key = prefsKey()
        val pinned = DesktopContentPrefs.hasDecode(key) &&
            DesktopContentPrefs.hasScale(key) &&
            DesktopContentPrefs.speed(key) != null
        if (prefsResolved && key == resolvedKey && pinned) return
        resolvedKey = key
        prefsResolved = true
        applyDecode(DesktopContentPrefs.decode(key) ?: DesktopContentPrefs.globalDecode())
        applySpeed(DesktopContentPrefs.speed(key) ?: 1f)
        applyVideoScale(DesktopContentPrefs.scale(key) ?: DesktopVideoScale.current())
    }

    fun hwdecCurrent(): String? = kernel?.hwdecCurrent()

    fun setVideoScale(target: DesktopVideoScale) {
        if (videoScale == target) return
        DesktopContentPrefs.setScale(prefsKey(), target)
        applyVideoScale(target)
        AppLog.i("echo-desktop-scale stored=" + target.stored)
    }

    fun applyGlobalVideoScale(target: DesktopVideoScale) {
        if (DesktopContentPrefs.hasScale(prefsKey())) return
        applyVideoScale(target)
    }

    private fun applyVideoScale(target: DesktopVideoScale) {
        videoScale = target
        kernel?.setVideoScale(target)
        ui.videoScale = target
    }

    fun markSkipStart() {
        val seconds = DesktopSkipRules.startSeconds(ui.positionMs, ui.durationMs) ?: return
        DesktopSkipMarks.setStart(skipKey, seconds)
    }

    fun markSkipEnd() {
        val seconds = DesktopSkipRules.endSeconds(ui.positionMs, ui.durationMs) ?: return
        DesktopSkipMarks.setEnd(skipKey, seconds)
    }

    fun resetSkipMarks() {
        DesktopSkipMarks.reset(skipKey)
    }

    fun clearSkipStart() {
        DesktopSkipMarks.setStart(skipKey, 0)
    }

    fun clearSkipEnd() {
        DesktopSkipMarks.setEnd(skipKey, 0)
    }

    fun skipStartText(): String = skipMarkText(DesktopSkipMarks.startSeconds(skipKey))

    fun skipEndText(): String = skipMarkText(DesktopSkipMarks.endSeconds(skipKey))

    private fun skipMarkText(seconds: Int): String = if (seconds <= 0) "" else formatTime(seconds * 1000L)

    fun cycleSpeed() {
        val index = SPEED_STEPS.indexOfFirst { Math.abs(it - ui.speed) < 0.01f }
        val next = SPEED_STEPS[(index + 1).mod(SPEED_STEPS.size)]
        setSpeed(next)
        ui.showTip(formatSpeed(next), false)
    }

    fun cycleAudio() {
        val active = kernel ?: return
        val tracks = active.tracks().filter { it.type == "audio" }
        if (tracks.isEmpty()) return
        val current = tracks.indexOfFirst { it.selected }
        val next = if (current < 0) tracks.first() else tracks.getOrNull(current + 1) ?: tracks.first()
        selectAudioTrack(next.id)
        ui.showTip(next.title.ifEmpty { next.lang.ifEmpty { next.codec } }, false)
    }

    fun togglePause() {
        if (ui.resolving || !ui.state.playState.isInPlaybackState) return
        val target = !ui.paused
        ui.paused = target
        playWhenReady = !target
        kernel?.setPaused(target)
        if (target) {
            if (!skipEndHandled) progress.flush(ui.positionMs, ui.durationMs)
        } else {
            playing = true
        }
    }

    fun seekTo(positionMs: Long) {
        val duration = ui.durationMs
        val target = if (duration > 0) positionMs.coerceIn(0, duration) else positionMs.coerceAtLeast(0)
        ui.positionMs = target
        val kernel = kernel ?: return
        val now = System.currentTimeMillis()
        seekIndicatorMinUntil = now + SEEK_INDICATOR_MIN_MS
        seekIndicatorUntil = now + SEEK_INDICATOR_TIMEOUT_MS
        ui.updatePlayState(PlayState.BUFFERING)
        kernel.seekTo(target)
    }

    fun seekBy(deltaMs: Long) {
        val duration = ui.durationMs
        val current = ui.positionMs
        val target = if (duration > 0) {
            (current + deltaMs).coerceIn(0, duration)
        } else {
            (current + deltaMs).coerceAtLeast(0)
        }
        ui.showSeekHint(current, target)
        seekTo(target)
    }

    fun setVolume(volume: Int) {
        ui.volume = volume.coerceIn(0, 100)
        kernel?.setVolume(ui.volume)
    }

    fun cycleSubtitle() {
        subtitles.cycle()
    }

    fun audioTracks(): List<DesktopMpvKernel.Track> = kernel?.tracks()?.filter { it.type == "audio" }.orEmpty()

    fun videoTracks(): List<DesktopMpvKernel.Track> = kernel?.tracks()?.filter { it.type == "video" }.orEmpty()

    fun subtitleTracks(): List<DesktopMpvKernel.Track> = kernel?.tracks()?.filter { it.type == "sub" }.orEmpty()

    fun selectAudioTrack(id: Long) {
        trackMemory.selectAudio(id)
    }

    fun selectVideoTrack(id: Long) {
        trackMemory.selectVideo(id)
    }

    fun selectSubtitleTrack(id: Long, remember: Boolean = true) {
        subtitles.selectTrack(id, remember)
    }

    fun applySubtitleStyle() {
        subtitles.applyStyle()
    }

    fun subtitleMemoryKey(): String = subtitles.memoryKey()

    fun setSubtitleFile(path: String) {
        subtitles.setFile(path)
    }

    fun trackLabel(track: DesktopMpvKernel.Track, number: Int): String = subtitles.label(track, number)

    fun stop() {
        if (!liveMode) progress.flush(ui.positionMs, ui.durationMs)
        playing = false
        loadCompleted = true
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        seekIndicatorUntil = 0L
        seekIndicatorMinUntil = 0L
        videoLiveNotified = false
        skipEndHandled = true
        kernel?.stop()
        clearDanmaku()
        ui.videoSuspended = true
        ui.firstFrameReady = false
        ui.updatePlayState(PlayState.IDLE)
        ui.resolving = false
        ui.clearTip()
        ui.live = false
        KV.put(KVKeys.PLAYER_IS_LIVE, false)
        ui.invalidateFrame()
    }

    fun close() {
        if (!liveMode) progress.flush(ui.positionMs, ui.durationMs)
        DesktopPlaybackPorts.updatePlayback(null, false)
        resolveTimeoutJob?.cancel()
        resolveTimeoutJob = null
        loadCompleted = true
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        awaitingResult = false
        skipEndHandled = true
        pendingDanmaku = ""
        queries.cancelPlayRequest()
        render?.close()
        render = null
        kernel?.close()
        kernel = null
        videoLiveNotified = false
        ui.frameSink = null
        ui.directVideo = false
        clearDanmaku()
        ui.videoSuspended = true
        ui.firstFrameReady = false
        ui.updatePlayState(PlayState.IDLE)
        ui.resolving = false
        ui.clearTip()
        ui.live = false
        KV.put(KVKeys.PLAYER_IS_LIVE, false)
    }

    override fun onFileLoaded() {
        loadCompleted = true
        awaitingLoad = false
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        postToUi {
            ui.resolving = false
            ui.updatePlayState(PlayState.PREPARED)
            ui.clearTip()
        }
        kernel?.let { active ->
            subtitles.onFileLoaded(active)
            trackMemory.onFileLoaded(active)
        }
    }

    override fun onTracksChanged() {
        val active = kernel ?: return
        postToUi {
            ui.audioTracks = active.tracks().filter { it.type == "audio" }
            ui.subtitleTracks = active.tracks().filter { it.type == "sub" }
        }
    }

    override fun onPlaybackRestart() {
        playing = true
        loadCompleted = true
        awaitingLoad = false
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        startPendingDanmaku()
        seekIndicatorUntil = maxOf(seekIndicatorMinUntil, System.currentTimeMillis())
        postToUi {
            ui.resolving = false
            ui.clearTip()
            if (System.currentTimeMillis() >= seekIndicatorUntil) {
                ui.updatePlayState(if (playWhenReady) PlayState.PLAYING else PlayState.PAUSED)
            }
            if (directVideo && !videoLiveNotified) {
                videoLiveNotified = true
                videoLive()
                ui.videoSuspended = false
                ui.firstFrameReady = true
            }
            val kernel = kernel ?: return@postToUi
            ui.audioTracks = kernel.tracks().filter { it.type == "audio" }
            ui.subtitleTracks = kernel.tracks().filter { it.type == "sub" }
        }
    }

    override fun onEndFile(reason: Int, error: Int) {
        if (loadFailedFast) return
        val generation = playGeneration
        if (awaitingLoad) {
            val waited = System.currentTimeMillis() - loadStartedAt
            if (reason == DesktopMpv.END_FILE_REASON_ERROR && waited >= LOAD_FAIL_FAST_MS) {
                loadCompleted = true
                loadFailedFast = true
                loadTimeoutJob?.cancel()
                loadTimeoutJob = null
                AppLog.i("echo-end-file fail-fast: reason=$reason err=$error waited=${waited}ms url=" + playingUrl.take(96))
                runCatching { kernel?.stop() }
                resolver.failPlay(if (liveMode) LIVE_OPEN_FAILED_TIP else LOAD_FAILED_TIP)
                return
            }
            AppLog.i("echo-end-file ignore awaiting-load reason=$reason")
            return
        }
        playing = false
        loadCompleted = true
        loadTimeoutJob?.cancel()
        loadTimeoutJob = null
        val failed = reason == DesktopMpv.END_FILE_REASON_ERROR || error != 0
        if (liveMode) {
            postToUi {
                if (failed) {
                    ui.updatePlayState(PlayState.ERROR)
                    ui.showTip("直播流中断（mpv $error）", true)
                } else {
                    ui.updatePlayState(PlayState.COMPLETED)
                    ui.showTip("直播流已结束", false)
                }
            }
            return
        }
        val rewindFrom = lastPositionMs
        val rewind = !failed && !resumeRewound && rewindFrom > 0 &&
            System.currentTimeMillis() - playbackStartedAt < INSTANT_END_MS
        postToUi {
            if (generation != playGeneration) {
                AppLog.i("echo-end-file ignore stale gen reason=$reason")
                return@postToUi
            }
            if (progressSuspended || awaitingLoad) {
                AppLog.i("echo-end-file ignore stale reason=$reason")
                return@postToUi
            }
            when {
                failed -> {
                    ui.updatePlayState(PlayState.ERROR)
                    ui.showTip(playFailureTip(error), true)
                }

                rewind -> {
                    resumeRewound = true
                    AppLog.i("echo-resume-at-end rewind from $rewindFrom")
                    WatchProgressStore.clear(progress.owner(), progressKey)
                    lastPositionMs = 0
                    vod?.let { play(sourceKey, it) }
                }

                else -> {
                    AppLog.i(
                        "echo-end-file eof pos=" + ui.positionMs + " dur=" + ui.durationMs +
                            " pct=" + progressPercent(ui.positionMs, ui.durationMs) +
                            " skipHandled=" + skipEndHandled + " skipEnd=" + DesktopSkipMarks.endSeconds(skipKey),
                    )
                    if (skipEndHandled) {
                        ui.updatePlayState(PlayState.COMPLETED)
                        progress.flush(ui.durationMs, ui.durationMs)
                        return@postToUi
                    }
                    if (recoverInterruptedEnd(ui.positionMs, ui.durationMs, "end-file")) return@postToUi
                    skipEndHandled = true
                    progress.flush(ui.durationMs, ui.durationMs)
                    if (advanceToNextEpisode(generation, "end-file")) return@postToUi
                    ui.showTip("已经是最后一集了!", false)
                    ui.updatePlayState(PlayState.COMPLETED)
                }
            }
        }
    }

    private fun playFailureTip(error: Int): String =
        if (error != 0) "播放出错（mpv $error）" else "播放失败：无法打开该地址，请切换线路或更换片源"

    private fun maybeSkipEnd(snapshot: DesktopMpvKernel.Snapshot, generation: Int) {
        if (liveMode || !playing || !loadCompleted || skipEndHandled || progressSuspended) return
        val et = DesktopSkipMarks.endSeconds(skipKey)
        if (!NearEndRules.shouldAdvance(snapshot.positionMs, snapshot.durationMs, et)) return
        skipEndHandled = true
        AppLog.i(
            "echo-skip-end pos=${snapshot.positionMs} dur=${snapshot.durationMs}" +
                " pct=${progressPercent(snapshot.positionMs, snapshot.durationMs)} et=$et key=$skipKey",
        )
        if (!advanceToNextEpisode(generation, "skip-end")) ui.showTip("已经是最后一集了!", false)
    }

    private fun advanceToNextEpisode(generation: Int, reason: String): Boolean {
        if (generation != playGeneration) return true
        val info = vod ?: run {
            AppLog.i("echo-advance-next: no vod reason=$reason")
            return false
        }
        val episodes = info.seriesMap?.get(info.playFlag) ?: run {
            AppLog.i("echo-advance-next: no flag=" + info.playFlag + " keys=" + info.seriesMap?.keys + " reason=$reason")
            return false
        }
        episodes.getOrNull(info.playIndex + 1) ?: run {
            AppLog.i("echo-advance-next: last index=" + info.playIndex + " size=" + episodes.size + " reason=$reason")
            return false
        }
        val finishedKey = progressKey
        val finishedOwner = progress.owner()
        playing = false
        AppLog.i(
            "echo-advance-next: from=${info.playIndex} to=${info.playIndex + 1} reason=$reason" +
                " pos=${ui.positionMs} dur=${ui.durationMs} pct=${progressPercent(ui.positionMs, ui.durationMs)}" +
                " et=${DesktopSkipMarks.endSeconds(skipKey)} gen=$generation",
        )
        play(sourceKey, info.copy(playIndex = info.playIndex + 1))
        if (!finishedKey.isNullOrEmpty()) {
            WatchProgressStore.clear(finishedOwner ?: "", finishedKey, discard = true)
        }
        return true
    }

    private fun handleEof(snapshot: DesktopMpvKernel.Snapshot, generation: Int) {
        skipEndHandled = true
        playing = false
        val rewindFrom = lastPositionMs
        val rewind = !resumeRewound && rewindFrom > 0 &&
            System.currentTimeMillis() - playbackStartedAt < INSTANT_END_MS
        AppLog.i(
            "echo-eof-detected rewind=" + rewind + " from=" + rewindFrom + " gen=" + generation +
                " pos=" + snapshot.positionMs + " dur=" + snapshot.durationMs +
                " pct=" + progressPercent(snapshot.positionMs, snapshot.durationMs),
        )
        if (rewind) {
            resumeRewound = true
            WatchProgressStore.clear(progress.owner(), progressKey)
            lastPositionMs = 0
            vod?.let { play(sourceKey, it) }
            return
        }
        if (recoverInterruptedEnd(snapshot.positionMs, snapshot.durationMs, "eof")) return
        progress.flush(snapshot.durationMs, snapshot.durationMs)
        if (!advanceToNextEpisode(generation, "eof")) {
            ui.showTip("已经是最后一集了!", false)
            ui.updatePlayState(PlayState.COMPLETED)
        }
    }

    private fun recoverInterruptedEnd(positionMs: Long, durationMs: Long, reason: String): Boolean {
        if (durationMs <= 0L || NearEndRules.reachedEnd(positionMs, durationMs)) return false
        val key = progressKey.orEmpty()
        if (key != interruptedEndKey || positionMs - interruptedEndPositionMs > INTERRUPTED_END_PROGRESS_MS) {
            interruptedEndCount = 0
        }
        interruptedEndKey = key
        interruptedEndPositionMs = positionMs
        interruptedEndCount++
        AppLog.i(
            "echo-eof-interrupted reason=$reason pos=$positionMs dur=$durationMs" +
                " pct=${progressPercent(positionMs, durationMs)} retry=$interruptedEndCount key=$key",
        )
        if (interruptedEndCount > MAX_INTERRUPTED_END_RETRIES) {
            progress.flush(positionMs, durationMs)
            progressSuspended = true
            ui.showTip("播放中断，请切换线路", true)
            ui.updatePlayState(PlayState.ERROR)
            return true
        }
        progress.flush(positionMs, durationMs)
        val info = vod ?: return false
        val retryKey = interruptedEndKey
        val retryCount = interruptedEndCount
        val retryPositionMs = interruptedEndPositionMs
        play(sourceKey, info)
        interruptedEndKey = retryKey
        interruptedEndCount = retryCount
        interruptedEndPositionMs = retryPositionMs
        resumeRewound = true
        ui.showLoadingTip("播放中断，正在重连")
        return true
    }

    override fun onTick(snapshot: DesktopMpvKernel.Snapshot) {
        if (awaitingLoad) return
        val generation = playGeneration
        if (ui.playState == PlayState.PREPARED && !skipEndHandled && !progressSuspended &&
            snapshot.positionMs > 0 && !snapshot.paused && !snapshot.ended
        ) {
            playing = true
        }
        if (directVideo && !videoLiveNotified && snapshot.positionMs > 0 &&
            snapshot.voConfigured && snapshot.videoWidth > 0 && snapshot.videoHeight > 0
        ) {
            videoLiveNotified = true
            videoLive()
            postToUi {
                ui.videoSuspended = false
                ui.firstFrameReady = true
            }
        }
        postToUi {
            if (generation != playGeneration) return@postToUi
            if (!liveMode && loadCompleted && !skipEndHandled && !progressSuspended && snapshot.ended) {
                handleEof(snapshot, generation)
                return@postToUi
            }
            if (uiBeatEnabled) {
                val now = System.currentTimeMillis()
                if (now - lastUiBeatAt >= UI_HEARTBEAT_MS) {
                    lastUiBeatAt = now
                    DesktopCrashLog.traceAsync("ui alive pos=" + snapshot.positionMs)
                }
            }
            ui.applySnapshot(snapshot)
            if (snapshot.videoWidth > 0 && snapshot.videoHeight > 0) {
                lastVideoWidth = snapshot.videoWidth
                lastVideoHeight = snapshot.videoHeight
                render?.requestSurface(surfaceWidth, surfaceHeight, snapshot.videoWidth, snapshot.videoHeight)
            }
            maybeSkipEnd(snapshot, generation)
            if (playing) {
                ui.updatePlayState(
                    when {
                        System.currentTimeMillis() < seekIndicatorUntil -> PlayState.BUFFERING
                        snapshot.buffering -> PlayState.BUFFERING
                        snapshot.paused -> PlayState.PAUSED
                        else -> PlayState.PLAYING
                    },
                )
            }
            progress.maybeSave(snapshot)
        }
    }

    override fun onShutdown() {
        postToUi { ui.updatePlayState(PlayState.IDLE) }
    }

    private fun ensureKernel(generation: Int): Boolean {
        if (generation != playGeneration) return false
        kernel?.let { return true }
        val wid = if (directVideo) videoHwnd() else null
        val created = DesktopMpvKernel.open(this, hwdec = hardwareDecode, wid = wid) ?: run {
            postToUi {
                ui.showTip("缺少播放内核（libmpv-2.dll）", true)
                ui.updatePlayState(PlayState.ERROR)
                ui.resolving = false
            }
            return false
        }
        created.setVideoScale(videoScale)
        if (wid != null) {
            kernel = created
            render = null
            postToUi {
                ui.frameSink = null
                ui.directVideo = true
            }
            return true
        }
        val host = created.createRenderHost { ui.frameTick++ } ?: run {
            postToUi {
                ui.showTip("渲染上下文创建失败", true)
                ui.updatePlayState(PlayState.ERROR)
                ui.resolving = false
            }
            created.close()
            return false
        }
        kernel = created
        render = host
        postToUi {
            ui.frameSink = host.sink
            ui.directVideo = false
        }
        return true
    }

    private fun handlePlayResult(json: JSONObject?) {
        if (!awaitingResult) {
            AppLog.i("echo-desktop-play ignore result without pending request")
            return
        }
        awaitingResult = false
        resolveTimeoutJob?.cancel()
        resolveTimeoutJob = null
        if (json == null) {
            resolver.failPlay(DesktopPlayFailure.consume(sourceKey) ?: "解析播放地址失败")
            return
        }
        val message = json.optString("msg", "")
        if (message.isNotEmpty()) {
            resolver.failPlay(message)
            return
        }
        val targetKey = json.optString("proKey", "")
        if (targetKey.isNotEmpty() && targetKey != progressKey) {
            AppLog.i("echo-desktop-play ignore stale result: ${targetKey.take(32)}")
            return
        }
        val flag = json.optString("flag", vod?.playFlag.orEmpty())
        val rawKey = json.optString("key", "")
        val resolved = resolver.firstUrl(json.opt("url"))
        val headers = resolver.extractHeaders(json)
        val parse = json.optString("parse", "0") == "1"
        val danmaku = pickDanmaku(json)
        val jx = json.optString("jx", "0") == "1"
        val playUrl = json.optString("playUrl", "")
        val url = resolved.ifEmpty {
            if (rawKey.startsWith("http://") || rawKey.startsWith("https://")) rawKey else ""
        }
        if (url.isEmpty()) {
            AppLog.i(
                "echo-desktop-play-empty-url: key=" + rawKey.take(96)
                    + " parse=" + json.optString("parse", "")
                    + " jx=" + json.optString("jx", "")
                    + " playUrl=" + playUrl.take(64)
                    + " json=" + json.toString().take(384),
            )
            if ((parse || jx) && playUrl.isNotEmpty() && rawKey.isNotEmpty()) {
                AppLog.i("echo-desktop-play-parse-fallback: ${rawKey.take(96)}")
                queueDanmaku(danmaku)
                postToUi { ui.resolving = false }
                resolver.resolveParse(flag, jx, playUrl, rawKey, headers)
                return
            }
            resolver.failPlay("该源未返回播放地址，试试切换线路或换源")
            return
        }
        if (resolved.isEmpty()) AppLog.i("echo-desktop-play-key-fallback: ${url.take(96)}")
        queueDanmaku(danmaku)
        postToUi { ui.resolving = false }
        if (parse || jx) {
            resolver.resolveParse(flag, jx, playUrl, url, headers)
        } else {
            resolver.startPlayback(vod?.playFlag ?: flag, playUrl + url, headers)
        }
    }

    internal fun postToUi(block: () -> Unit) {
        SwingUtilities.invokeLater(block)
    }

    private companion object {

        private const val TAG = "DesktopPlayback"

        private const val SAVE_INTERVAL_MS = 5_000L

        private const val UI_HEARTBEAT_MS = 2_000L

        private const val SEEK_INDICATOR_MIN_MS = 350L

        private const val SEEK_INDICATOR_TIMEOUT_MS = 3_000L

        private const val RESOLVE_TIMEOUT_MS = 25_000L

        private const val INSTANT_END_MS = 3_000L

        private const val INTERRUPTED_END_PROGRESS_MS = 60_000L

        private const val MAX_INTERRUPTED_END_RETRIES = 2

        private const val LOAD_FAIL_FAST_MS = 1_200L

        private const val LOAD_FAILED_TIP = "视频分片无法访问，源文件可能已失效"

        private const val LIVE_OPEN_FAILED_TIP = "直播流无法打开（链接可能已失效）"

        private val SPEED_STEPS = listOf(1.0f, 1.25f, 1.5f, 2.0f)
    }
}

internal const val RESUME_END_GUARD_MS = 5_000L

internal fun clampResumePosition(savedMs: Long, durationMs: Long): Long {
    if (savedMs <= 0) return 0L
    if (durationMs > 0 && savedMs >= durationMs - RESUME_END_GUARD_MS) return 0L
    return savedMs
}

internal fun progressPercent(positionMs: Long, durationMs: Long): Int =
    if (durationMs <= 0L) -1 else (positionMs * 100L / durationMs).toInt()

internal fun pickDanmaku(json: JSONObject): String {
    val direct = json.optString("danmaku", "").trim()
    if (direct.isNotEmpty()) return direct
    return json.optJSONObject("extra")?.optString("danmaku").orEmpty().trim()
}
