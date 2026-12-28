package com.github.avbox.osc.player

import android.text.TextUtils
import com.github.avbox.osc.R
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.player.core.SlowOpenSignal
import com.github.avbox.osc.player.engine.MediaSources
import com.github.avbox.osc.player.engine.SourcePolicy
import com.github.avbox.osc.player.core.PlayState
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.server.ControlManager
import com.github.avbox.osc.server.ProxySiteKey
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.util.ImgUtil
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5
import com.github.avbox.osc.sourcedata.Thunder
import com.github.avbox.osc.util.AppContextHolder
import org.json.JSONException
import org.json.JSONObject
import java.util.HashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PlaybackStarter(private val host: Host) {

    interface Host {
        fun attemptState(): PlaybackAttemptState

        fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState)

        fun view(): PlaybackViewBridge?

        fun vod(): VodInfo?

        fun playerCfg(): JSONObject?

        fun sourceKey(): String

        fun currentSeries(flag: String?, index: Int): VodInfo.VodSeries?

        fun playSubtitle(): String?

        fun progressKey(): String?

        fun progressOwner(): String?

        fun startedProgressKey(): String?

        fun isSameContentRestart(): Boolean

        fun subtitleCacheKey(): String?

        fun setProgressKey(key: String?)

        fun setSubtitleCacheKey(key: String?)

        suspend fun getSavedProgress(url: String?): Long

        fun inheritProgressFrom(key: String?, position: Long)

        fun inheritProgressIfNeeded()

        fun migrateProgressOnLineSwitch()

        fun clearInheritProgress()

        fun handleResolvePlayUrlFailed(err: String)

        fun publishTitle()

        fun beginNewPlay()

        fun consumeReusePlayerOnSwitch(): Boolean

        fun stopParse()

        fun initParseLoadFound()

        fun setWebPlayUrl(url: String?)

        fun setWebHeaderMap(headers: HashMap<String, String>?)

        fun startResolvePlayUrlTimeout()

        fun startSwitchLinePlayTimeout(isoSession: Boolean)

        fun cancelPlayTimeout()

        fun closeCastPrepare()

        fun setPlayTimeoutBasePosition(position: Long)

        fun invalidatePreload()

        fun syncDecodeFromGlobal()

        fun preloadConsumeResult(key: String?): Boolean

        fun sourceViewModel(): SourceQueries?

        fun resolverNextGen()

        fun resolverCurrentGen(): Int

        fun resolverIsParseResultCurrent(gen: Int): Boolean

        fun resolverCancelParseTimeout()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun play(reset: Boolean) {
        val prepareOnly = host.attemptState().castPrepareOnly
        if (prepareOnly) AppLog.i("echo-cast prepare: resolve only, no playback side effects")
        host.updateAttemptState { it.copy(switchStopPending = false) }
        host.resolverNextGen()
        host.invalidatePreload()
        host.view()?.hidePreloadReadyTip()
        val vod = host.vod() ?: return
        val kernelPresent = host.view()?.mediaPlayer() != null
        val reusePlayer = if (prepareOnly) {
            false
        } else {
            val idleKernelReused = isIdleKernelReusable(kernelPresent)
            val crossContentReuseAllowed = isCrossContentReuseAllowed()
            val reuseAllowed = host.consumeReusePlayerOnSwitch() || idleKernelReused || crossContentReuseAllowed
            KernelReusePolicy.decide(kernelPresent, false, false, reuseAllowed) == KernelDecision.REUSE
        }
        if (!prepareOnly) {
            host.updateAttemptState { it.copy(switchingPlayback = true) }
            val sameContentRestart = !reset && host.isSameContentRestart()
            host.view()?.onNewPlayStarted(sameContentRestart)
            host.view()?.clearArtwork()
        }
        val vs = host.currentSeries(vod.playFlag, vod.playIndex)
        if (vs == null) {
            host.handleResolvePlayUrlFailed(PlaybackController.str(R.string.player_get_info_error))
            return
        }
        if (!prepareOnly) {
            val startedKey = host.startedProgressKey()
            val sameContentReuse = startedKey != null
                && !KernelReusePolicy.isCrossContentSwitch(startedKey, host.progressKey())
            if (sameContentReuse) {
                host.view()?.showTip("", true, false)
            } else {
                host.view()?.showTip(PlaybackController.str(R.string.player_getting_info), true, false)
            }
            host.publishTitle()
        }

        host.stopParse()
        host.beginNewPlay()
        host.syncDecodeFromGlobal()
        host.setWebPlayUrl(null)
        host.setWebHeaderMap(null)
        host.initParseLoadFound()

        if (!prepareOnly) {
            host.view()?.stopOtherPlayers()
            host.view()?.resetDanmu()
            host.view()?.clearLyric()
            if (reusePlayer) {
                savePreviousContentProgress()
                host.view()?.clearVideoFrame()
            } else if (kernelPresent) {
                host.view()?.releasePlayer()
            }
            ImgUtil.clearMemoryCache()
        }
        host.setSubtitleCacheKey(
            vod.sourceKey + "-" + vod.id + "-" + vod.playFlag + "-"
                + vod.playIndex + "-" + vs.name + "-subt"
        )
        host.setProgressKey(vod.sourceKey + vod.id + vod.playFlag + vod.playIndex + vs.name)
        if (!prepareOnly) {
            PlaybackProgress.onEpisodeStart(host.vod())
        }
        host.startResolvePlayUrlTimeout()
        val inherit = host.attemptState()
        if (inherit.pendingInheritProgress > 0 && !TextUtils.isEmpty(inherit.pendingInheritKey)) {
            if (!prepareOnly) host.inheritProgressFrom(inherit.pendingInheritKey, inherit.pendingInheritProgress)
            AppLog.i("echo-switchSource inherit progress " + inherit.pendingInheritProgress + "ms from " + inherit.pendingInheritKey)
        }
        host.updateAttemptState { it.copy(pendingInheritKey = null, pendingInheritProgress = 0) }
        if (reset && !prepareOnly) {
            host.clearInheritProgress()
            WatchProgressStore.clear(host.progressOwner(), host.progressKey())
            val subtitleCacheKey = MD5.string2MD5(host.subtitleCacheKey())
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                AppGraph.cacheRepository.delete(subtitleCacheKey, 0)
            }
        } else if (!prepareOnly) {
            host.migrateProgressOnLineSwitch()
            host.inheritProgressIfNeeded()
            host.view()?.setSubtitleViewVisible(false)
        }

        val seriesUrl = requireNotNull(vs.url)
        val thunderGen = host.resolverCurrentGen()
        val magnetPending = Thunder.isMagnetUrl(seriesUrl)
        if (Thunder.play(seriesUrl, object : Thunder.ThunderCallback {
                override fun status(code: Int, info: String) {
                    host.view()?.showTip(info, code >= 0, code < 0)
                }

                override fun list(urlMap: MutableMap<Int, String>) {
                }

                override fun play(url: String) {
                    playUrl(thunderGen, url, null)
                }
            })
        ) {
            host.view()?.showParse(false)
            if (magnetPending && !prepareOnly) {
                host.cancelPlayTimeout()
                host.view()?.showTip(PlaybackController.str(R.string.thunder_parsing), true, false)
            }
            return
        }

        if (host.preloadConsumeResult(host.progressKey())) return
        val svm = host.sourceViewModel()
        if (svm != null) {
            svm.getPlay(host.sourceKey(), vod.playFlag, host.progressKey(), vs.url, host.subtitleCacheKey())
        }
    }

    private fun isIdleKernelReusable(kernelPresent: Boolean): Boolean {
        if (!kernelPresent) return false
        val bridge = host.view() ?: return false
        return bridge.playState() == PlayState.IDLE
    }

    fun isCrossContentReuseAllowed(): Boolean {
        val bridge = host.view() ?: return false
        if (bridge.mediaPlayer() == null) return false
        return !bridge.isKernelErrored()
    }

    private fun savePreviousContentProgress() {
        val bridge = host.view() ?: return
        if (TextUtils.isEmpty(host.progressKey())) return
        val position = bridge.currentPosition()
        if (position <= 0) return
        WatchProgressStore.save(host.progressOwner(), host.progressKey(), position, bridge.duration())
    }

    fun playUrl(gen: Int, url: String, headers: HashMap<String, String>?) {
        if (!host.resolverIsParseResultCurrent(gen)) {
            AppLog.i("echo-ignore stale parse result")
            return
        }
        playUrl(url, headers)
    }

    fun playUrl(url: String, headers: HashMap<String, String>?) {
        host.syncDecodeFromGlobal()
        val target = attachProxySiteKey(url)
        host.updateAttemptState { it.copy(localProxySession = SourcePolicy.isLocalProxyUrl(target)) }
        SlowOpenSignal.reset()
        host.startSwitchLinePlayTimeout(MediaSources.isoHeaders(headers))
        goPlayUrl(target, headers)
    }

    fun goPlayUrl(url: String, headers: HashMap<String, String>?) {
        host.updateAttemptState { it.copy(isoSession = MediaSources.isoHeaders(headers)) }
        if (host.attemptState().castAborted) {
            AppLog.i("echo-cast abort: drop late play url")
            host.cancelPlayTimeout()
            return
        }
        AppLog.i("echo-goPlayUrl:" + url)
        if (TextUtils.isEmpty(url)) {
            host.handleResolvePlayUrlFailed(PlaybackController.str(R.string.player_play_url_empty))
            return
        }
        val bridge = host.view()
        if (bridge == null || !bridge.isPageAlive()) return
        val generation = host.resolverCurrentGen()
        val finalUrl = url
        scope.launch {
            val live = host.view()
            if (live == null || !live.isPageAlive()) return@launch
            if (host.attemptState().switchStopPending) {
                AppLog.i("echo-ignore goPlayUrl while source switching")
                return@launch
            }
            if (host.attemptState().castAborted) {
                AppLog.i("echo-cast abort: drop late play url")
                host.cancelPlayTimeout()
                return@launch
            }
            if (generation != host.resolverCurrentGen()) {
                AppLog.i("echo-ignore goPlayUrl of stale parse result")
                host.resolverCancelParseTimeout()
                return@launch
            }
            host.setWebPlayUrl(finalUrl)
            host.stopParse()
            if (host.attemptState().castPrepareOnly) {
                host.closeCastPrepare()
                host.cancelPlayTimeout()
                AppLog.i("echo-cast prepare: url resolved, keep playback off")
                return@launch
            }
            if (host.view() == null) return@launch
            var targetUrl = finalUrl
            try {
                val playerType = requireNotNull(host.playerCfg()).getInt("pl")
                if (playerType >= 10 && PlayerCatalog.exists(playerType)) {
                    host.view()?.releasePlayer()
                    val vod = host.vod()
                    val seriesMap = vod?.seriesMap
                    val series = if (vod == null || seriesMap == null) {
                        null
                    } else {
                        seriesMap[vod.playFlag]
                    }
                    val vs = if (vod == null || series == null || vod.playIndex < 0 || vod.playIndex >= series.size) {
                        null
                    } else {
                        series[vod.playIndex]
                    }
                    val playTitle = requireNotNull(vod).name + if (vs == null) "" else " " + vs.name
                    host.view()?.showTip(PlaybackController.str(R.string.player_call_external_play, PlayerCatalog.name(playerType)), true, false)
                    val progress = host.getSavedProgress(host.progressKey())
                    val callResult = host.view()?.playExternalPlayer(
                        playerType, targetUrl, playTitle, host.playSubtitle(), headers, progress
                    ) ?: false
                    host.view()?.showTip(
                        PlaybackController.str(
                            R.string.player_call_external_result,
                            PlayerCatalog.name(playerType),
                            if (callResult) PlaybackController.str(R.string.common_success) else PlaybackController.str(R.string.common_failed)
                        ),
                        callResult,
                        !callResult
                    )
                    return@launch
                }
            } catch (e: JSONException) {
                AppLog.e("PlaybackController", e)
            }
            host.setPlayTimeoutBasePosition(host.getSavedProgress(host.progressKey()))
            val forceExoPlayer = targetUrl.startsWith("data:application/dash+xml;base64,")
                || targetUrl.contains(".mpd") || targetUrl.contains("type=mpd")
            if (targetUrl.startsWith("data:application/dash+xml;base64,")) {
                host.view()?.applyPlayerConfigToView()
                requireNotNull(AppContextHolder.context()) { "app instance not ready" }
                PlaybackDashSlot.data = targetUrl.split("base64,")[1]
                targetUrl = ControlManager.get().getAddress(true) + "dash/proxy.mpd"
            } else if (targetUrl.contains(".mpd") || targetUrl.contains("type=mpd")) {
                host.view()?.applyPlayerConfigToView()
            } else {
                host.view()?.applyPlayerConfigToView()
            }
            if (PlaybackController.looksLikeAudioUrl(targetUrl)) {
                host.view()?.useTextureRenderForAudio()
            }
            if (host.attemptState().castAborted) {
                AppLog.i("echo-cast abort: drop play url at fire")
                host.cancelPlayTimeout()
                return@launch
            }
            if (generation != host.resolverCurrentGen()) {
                AppLog.i("echo-ignore play url at fire: stale generation")
                return@launch
            }
            if (host.attemptState().castPrepareOnly) {
                AppLog.i("echo-cast prepare: drop play url at fire")
                host.cancelPlayTimeout()
                return@launch
            }
            host.view()?.startVideoPlayback(targetUrl, headers, forceExoPlayer)
        }
    }

    private fun attachProxySiteKey(url: String): String = ProxySiteKey.attach(url, host.sourceKey())
}
