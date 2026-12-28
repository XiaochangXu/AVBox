package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

internal interface DetailLoadGateway {
    val results: Flow<AbsXml?>

    fun getDetail(sourceKey: String, vodId: String, fallback: Boolean, requestToken: Int)

    fun invalidateDetail(sourceKey: String, vodId: String)

    fun cancelDetail()
}

internal interface DetailHistoryGateway {
    suspend fun read(sourceKey: String, vodId: String): VodInfo?
}

internal interface DetailLoadSourcePort {
    fun onLoadStarted(sourceKey: String)

    fun onDetailUnavailable()

    fun shouldIgnoreDetailResult(): Boolean

    fun onCandidateDetailAccepted()

    fun onDetailSourceError(msg: String?): Boolean

    fun onDetailResultEmpty(msg: String?, sourceError: Boolean)

    fun restoredSelection(info: VodInfo): Pair<String?, Int>

    fun resetForBuiltDetail()

    fun onDetailContentReady(info: VodInfo, hasPlayable: Boolean)
}

internal data class DetailLoadTarget(
    val vodId: String,
    val sourceKey: String,
    val vodName: String,
    val vodPicture: String,
    val info: VodInfo?,
)

internal interface DetailLoadHost {
    fun target(): DetailLoadTarget

    fun assignTarget(vodId: String, sourceKey: String)

    fun refreshCollectState(sourceKey: String, vodId: String)

    fun publishVodInfo(info: VodInfo?)

    fun setPageState(state: DetailPageState)

    fun bumpRevision()

    fun updateSourceKey(sourceKey: String)

    fun updateVodName(name: String?)

    fun toast(message: String)
}

internal class DetailLoadCoordinator(
    private val scope: CoroutineScope,
    private val gateway: DetailLoadGateway,
    private val directory: DetailSourceDirectory,
    private val history: DetailHistoryGateway,
    private val source: DetailLoadSourcePort,
    private val host: DetailLoadHost,
    private val noPlayableText: () -> String,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) {

    private var requestToken = 0
    private var buildToken = 0
    private var retryTarget: String? = null
    private var retryJob: Job? = null

    init {
        scope.launch {
            gateway.results.collect { data ->
                if (DetailResponseGuard.isCurrent(requestToken, data?.detailToken)) onDetailResult(data)
            }
        }
    }

    fun load(vid: String, key: String, force: Boolean = false) {
        val token = ++requestToken
        host.assignTarget(vid.orEmpty(), key.orEmpty())
        val target = host.target()
        source.onLoadStarted(target.sourceKey)
        host.refreshCollectState(target.sourceKey, target.vodId)
        if (DetailResponseGuard.isUnloadableTarget(target.vodId, directory.source(target.sourceKey) == null)) {
            source.onDetailUnavailable()
            return
        }
        if (force) gateway.invalidateDetail(target.sourceKey, target.vodId)
        host.setPageState(DetailPageState.Loading)
        gateway.getDetail(target.sourceKey, target.vodId, false, token)
    }

    fun loadFallbackCandidate(vid: String, key: String) {
        host.assignTarget(vid, key)
        val target = host.target()
        host.refreshCollectState(target.sourceKey, target.vodId)
        gateway.getDetail(target.sourceKey, target.vodId, true, requestToken)
    }

    fun bumpRequestToken() {
        requestToken += 1
    }

    fun retry() {
        retryTarget = null
        val target = host.target()
        load(target.vodId, target.sourceKey, force = true)
    }

    fun retryDetailOnce(reason: String): Boolean {
        val target = host.target()
        val key = target.sourceKey
        val id = target.vodId
        if (id.isEmpty()) return false
        val retryKey = key + "|" + id
        if (retryTarget == retryKey) return false
        retryTarget = retryKey
        AppLog.i("echo-detail-retry key=$key id=$id reason=$reason")
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(DETAIL_RETRY_DELAY_MS)
            val current = host.target()
            if (current.sourceKey == key && current.vodId == id) load(id, key, force = true)
        }
        return true
    }

    fun cancelRetry() {
        retryJob?.cancel()
        retryJob = null
    }

    fun clearRetryTarget() {
        retryTarget = null
    }

    fun cancelRequest() {
        gateway.cancelDetail()
    }

    fun onDetailResult(absXml: AbsXml?) {
        if (source.shouldIgnoreDetailResult()) return
        val target = host.target()
        if (absXml != null && !absXml.sourceKey.isNullOrEmpty() && absXml.sourceKey != target.sourceKey) return
        val videoList = absXml?.movie?.videoList
        val detailToken = ++buildToken
        if (videoList != null && videoList.isNotEmpty()) {
            source.onCandidateDetailAccepted()
            if (isSourceErrorMsg(absXml?.msg)) {
                source.onDetailSourceError(absXml?.msg)
                return
            }
            val detailVideo = videoList[0]
            detailVideo.id = target.vodId
            if (detailVideo.name.isNullOrEmpty()) detailVideo.name = target.vodName
            if (detailVideo.name.isNullOrEmpty()) detailVideo.name = "TVBox"
            if (detailVideo.pic.isNullOrEmpty() && target.vodPicture.isNotEmpty()) {
                detailVideo.pic = target.vodPicture
            }
            val keep = target.info?.takeIf { it.sourceKey == detailVideo.sourceKey }
            val keepFlag = keep?.playFlag
            val keepIndex = keep?.playIndex
            var info = VodInfo.fromVideo(detailVideo)
            info = info.copy(sourceKey = detailVideo.sourceKey)
            val updatedSourceKey = detailVideo.sourceKey ?: target.sourceKey
            host.updateSourceKey(updatedSourceKey)
            val recordKey = updatedSourceKey
            val recordId = target.vodId
            scope.launch {
                val record = withContext(ioContext) { history.read(recordKey, recordId) }
                if (detailToken != buildToken) return@launch
                val current = host.target()
                if (current.sourceKey != recordKey || current.vodId != recordId) return@launch
                info = if (record != null) {
                    info.copy(
                        playIndex = maxOf(record.playIndex, 0),
                        playFlag = record.playFlag,
                        playerCfg = record.playerCfg,
                        reverseSort = record.reverseSort,
                    )
                } else {
                    info.copy(playIndex = 0, playFlag = null, playerCfg = "", reverseSort = false)
                }
                if (info.reverseSort) info.reverse()
                if (info.playFlag == null || info.seriesMap?.containsKey(info.playFlag) != true) {
                    info = info.copy(playFlag = info.seriesMap?.keys?.firstOrNull())
                }
                if (keepFlag != null && info.seriesMap?.containsKey(keepFlag) == true) {
                    info = info.copy(
                        playFlag = keepFlag,
                        playIndex = (keepIndex ?: 0).coerceIn(0, (info.seriesMap?.get(keepFlag)?.size ?: 1) - 1),
                    )
                }
                val restored = source.restoredSelection(info)
                info = info.copy(playFlag = restored.first, playIndex = restored.second)
                source.resetForBuiltDetail()
                val playingList = info.seriesMap?.get(info.playFlag)
                if (!playingList.isNullOrEmpty()) {
                    info = info.copy(playIndex = info.playIndex.coerceIn(0, playingList.size - 1))
                }
                host.publishVodInfo(info)
                source.onDetailContentReady(info, hasPlayable = !playingList.isNullOrEmpty())
                host.updateVodName(detailVideo.name)
                host.setPageState(DetailPageState.Ready)
                host.bumpRevision()
                if (playingList.isNullOrEmpty()) {
                    if (retryDetailOnce("no-line")) return@launch
                    val now = host.target()
                    AppLog.i("echo-detail-no-line key=${now.sourceKey} id=${now.vodId} name=${info.name}")
                    host.toast(noPlayableText())
                }
            }
        } else {
            source.onDetailResultEmpty(absXml?.msg, isSourceErrorMsg(absXml?.msg))
        }
    }

    companion object {
        private const val DETAIL_RETRY_DELAY_MS = 700L

        private const val SOURCE_EMPTY_MSG = "数据列表" // i18n: keep(源错误消息判据值,只比较不展示)

        internal fun isSourceErrorMsg(msg: String?): Boolean =
            !msg.isNullOrEmpty() && msg != SOURCE_EMPTY_MSG
    }
}
