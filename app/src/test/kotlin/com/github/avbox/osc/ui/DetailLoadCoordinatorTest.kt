package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailLoadCoordinatorTest {

    private data class LoadRequest(
        val sourceKey: String,
        val vodId: String,
        val fallback: Boolean,
        val requestToken: Int,
    )

    private data class SearchRequest(val sourceKey: String, val title: String, val token: String)

    private class FakeGateway : DetailLoadGateway {
        override val results = MutableSharedFlow<AbsXml?>(extraBufferCapacity = 64)
        val requests = ArrayList<LoadRequest>()
        val invalidated = ArrayList<String>()
        var cancelCount = 0
        var onEvent: (String) -> Unit = {}

        override fun getDetail(sourceKey: String, vodId: String, fallback: Boolean, requestToken: Int) {
            requests.add(LoadRequest(sourceKey, vodId, fallback, requestToken))
            onEvent("get:$sourceKey|$vodId|$fallback|$requestToken")
        }

        override fun invalidateDetail(sourceKey: String, vodId: String) {
            invalidated.add("$sourceKey|$vodId")
            onEvent("invalidate:$sourceKey|$vodId")
        }

        override fun cancelDetail() {
            cancelCount += 1
            onEvent("cancel-detail")
        }

        fun emit(xml: AbsXml?) {
            check(results.tryEmit(xml))
        }
    }

    private class FakeDirectory(initial: List<DetailSearchSource>) : DetailSourceDirectory {
        val sources = LinkedHashMap<String, DetailSearchSource>().apply {
            initial.forEach { put(it.key, it) }
        }

        override fun searchSources(): List<DetailSearchSource> = sources.values.toList()

        override fun source(key: String): DetailSearchSource? = sources[key]
    }

    private class FakeHistory : DetailHistoryGateway {
        val reads = ArrayList<String>()
        val pending = ArrayList<CompletableDeferred<VodInfo?>>()
        var record: VodInfo? = null
        var onEvent: (String) -> Unit = {}

        override suspend fun read(sourceKey: String, vodId: String): VodInfo? {
            reads.add("$sourceKey|$vodId")
            onEvent("history:$sourceKey|$vodId")
            if (pending.isNotEmpty()) return pending.removeAt(0).await()
            return record
        }
    }

    private class FakeSourcePort : DetailLoadSourcePort {
        var ignoreResult = false
        var restored: (VodInfo) -> Pair<String?, Int> = { it.playFlag to it.playIndex }
        val restoredCalls = ArrayList<VodInfo>()
        val emptyCalls = ArrayList<Pair<String?, Boolean>>()
        val sourceErrorMsgs = ArrayList<String?>()
        val contentReadyInfos = ArrayList<VodInfo>()
        var unavailableCount = 0
        var acceptedCount = 0
        var onEvent: (String) -> Unit = {}

        override fun onLoadStarted(sourceKey: String) {
            onEvent("load-started:$sourceKey")
        }

        override fun onDetailUnavailable() {
            unavailableCount += 1
            onEvent("unavailable")
        }

        override fun shouldIgnoreDetailResult(): Boolean = ignoreResult

        override fun onCandidateDetailAccepted() {
            acceptedCount += 1
            onEvent("accepted")
        }

        override fun onDetailSourceError(msg: String?): Boolean {
            sourceErrorMsgs.add(msg)
            onEvent("source-error:$msg")
            return true
        }

        override fun onDetailResultEmpty(msg: String?, sourceError: Boolean) {
            emptyCalls.add(msg to sourceError)
            onEvent("empty:$msg:$sourceError")
        }

        override fun restoredSelection(info: VodInfo): Pair<String?, Int> {
            restoredCalls.add(info)
            onEvent("restored-selection")
            return restored(info)
        }

        override fun resetForBuiltDetail() {
            onEvent("reset-built")
        }

        override fun onDetailContentReady(info: VodInfo, hasPlayable: Boolean) {
            contentReadyInfos.add(info)
            onEvent("content-ready:${info.playFlag}/${info.playIndex}:$hasPlayable")
        }
    }

    private class FakeHost : DetailLoadHost {
        var vodId = ""
        var sourceKey = ""
        var firstSourceKey = ""
        var vodName = ""
        var vodPicture = ""
        var info: VodInfo? = null
        var page: DetailPageState = DetailPageState.Loading
        var revision = 0
        val published = ArrayList<VodInfo>()
        val toasts = ArrayList<String>()
        val collectRefreshes = ArrayList<String>()
        var onEvent: (String) -> Unit = {}

        override fun target(): DetailLoadTarget =
            DetailLoadTarget(vodId, sourceKey, vodName, vodPicture, info)

        override fun assignTarget(vodId: String, sourceKey: String) {
            this.vodId = vodId
            this.sourceKey = sourceKey
            firstSourceKey = sourceKey
            onEvent("assign:$vodId@$sourceKey")
        }

        override fun refreshCollectState(sourceKey: String, vodId: String) {
            collectRefreshes.add("$sourceKey|$vodId")
            onEvent("refresh-collect:$sourceKey|$vodId")
        }

        override fun publishVodInfo(info: VodInfo?) {
            this.info = info
            if (info != null) published.add(info)
            onEvent("publish:${info?.playFlag}/${info?.playIndex}")
        }

        override fun setPageState(state: DetailPageState) {
            page = state
            onEvent("page:$state")
        }

        override fun bumpRevision() {
            revision += 1
            onEvent("bump")
        }

        override fun updateSourceKey(sourceKey: String) {
            this.sourceKey = sourceKey
            onEvent("source-key:$sourceKey")
        }

        override fun updateVodName(name: String?) {
            vodName = name ?: vodName
            onEvent("vod-name:$vodName")
        }

        override fun toast(message: String) {
            toasts.add(message)
            onEvent("toast:$message")
        }
    }

    private class Harness(
        sources: List<DetailSearchSource> = listOf(
            DetailSearchSource("A", "站点A", true),
            DetailSearchSource("B", "站点B", true),
            DetailSearchSource("C", "站点C", true),
        ),
        initialVodId: String = "vod",
        initialSourceKey: String = "A",
        initialVodName: String = "Alpha",
        initialVodPicture: String = "",
        initialInfo: VodInfo? = null,
    ) {
        val scope = TestScope()
        val events = ArrayList<String>()
        val gateway = FakeGateway()
        val directory = FakeDirectory(sources)
        val history = FakeHistory()
        val source = FakeSourcePort()
        val host = FakeHost().apply {
            vodId = initialVodId
            sourceKey = initialSourceKey
            firstSourceKey = initialSourceKey
            vodName = initialVodName
            vodPicture = initialVodPicture
            info = initialInfo
        }
        val loader = DetailLoadCoordinator(
            scope = scope,
            gateway = gateway,
            directory = directory,
            history = history,
            source = source,
            host = host,
            noPlayableText = { "no-playable" },
            ioContext = StandardTestDispatcher(scope.testScheduler),
        )

        init {
            gateway.onEvent = { events.add(it) }
            history.onEvent = { events.add(it) }
            source.onEvent = { events.add(it) }
            host.onEvent = { events.add(it) }
            scope.runCurrent()
        }

        fun load(vid: String = "vod", key: String = "A", force: Boolean = false) {
            loader.load(vid, key, force)
            scope.runCurrent()
        }

        fun emit(xml: AbsXml?) {
            gateway.emit(xml)
            scope.runCurrent()
        }

        fun advance(ms: Long) {
            scope.advanceTimeBy(ms)
            scope.runCurrent()
        }
    }

    private class FakeSearch : DetailSearchGateway {
        override val results = MutableSharedFlow<AbsXml?>(extraBufferCapacity = 32)
        val requests = ArrayList<SearchRequest>()
        var cancelCount = 0
        var onEvent: (String) -> Unit = {}

        override fun getSearch(sourceKey: String, title: String, token: String) {
            requests.add(SearchRequest(sourceKey, title, token))
            onEvent("search:$sourceKey|$title|$token")
        }

        override fun cancelSearch() {
            cancelCount += 1
            onEvent("cancel-search")
        }

        fun emit(sourceKey: String, token: String, title: String, vararg ids: String) {
            val videoList = ids.map { id ->
                Movie.Video().apply {
                    this.id = id
                    this.name = title
                    this.sourceKey = sourceKey
                }
            }
            val xml = AbsXml().apply {
                this.sourceKey = sourceKey
                searchToken = token
                movie = Movie().apply {
                    this.videoList = videoList.toMutableList()
                }
            }
            check(results.tryEmit(xml))
        }
    }

    private class FlowHost : DetailSourceHost, DetailLoadHost {
        lateinit var loader: DetailLoadCoordinator
        var vodId = "vod"
        var sourceKey = "A"
        var firstSourceKey = "A"
        var vodName = "Alpha"
        var vodPicture = ""
        var info: VodInfo? = null
        var fullScreen = false
        var page: DetailPageState = DetailPageState.Loading
        var revision = 0
        var previousResult = false
        val published = ArrayList<VodInfo>()
        val toasts = ArrayList<String>()
        val notices = ArrayList<DetailSourceNotice>()
        val emptyMessages = ArrayList<String?>()
        val finishMessages = ArrayList<String>()
        var onEvent: (String) -> Unit = {}

        override fun content(): DetailSourceContent =
            DetailSourceContent(vodId, sourceKey, firstSourceKey, vodName, vodPicture, info, fullScreen)

        override fun loadDetail(vodId: String, sourceKey: String) {
            loader.load(vodId, sourceKey)
        }

        override fun loadFallbackCandidate(vodId: String, sourceKey: String) {
            loader.loadFallbackCandidate(vodId, sourceKey)
        }

        override fun cancelFallbackRequest() {
            loader.cancelRequest()
        }

        override fun cancelDetailRetry() {
            loader.cancelRetry()
        }

        override fun clearDetailRetryTarget() {
            loader.clearRetryTarget()
        }

        override fun stopPlaybackForSourceSwitch() {
            onEvent("stop")
        }

        override fun updateCandidateDisplay(name: String?, picture: String?) {
            vodName = name ?: vodName
            vodPicture = picture ?: vodPicture
            onEvent("display")
        }

        override fun restoreStash(stash: DetailSourceStash) {
            loader.bumpRequestToken()
            publishVodInfo(stash.info)
            vodId = stash.vodId
            sourceKey = stash.sourceKey
            firstSourceKey = stash.firstSourceKey
            vodName = stash.vodName
            vodPicture = stash.vodPicture
            onEvent("restore")
        }

        override fun finishRollback(wasPlaying: Boolean) {
            page = DetailPageState.Ready
            bumpRevision()
            onEvent("rollback-finish:$wasPlaying")
        }

        override fun notify(notice: DetailSourceNotice) {
            notices.add(notice)
            onEvent("notice:$notice")
        }

        override fun enterEmpty(msg: String?) {
            emptyMessages.add(msg)
            page = DetailPageState.Empty(msg)
            onEvent("empty:$msg")
        }

        override fun isPageReady(): Boolean = page == DetailPageState.Ready

        override fun retryDetailOnce(reason: String): Boolean = loader.retryDetailOnce(reason)

        override fun restorePreviousTarget(reason: String?): Boolean {
            onEvent("restore-previous:$reason")
            return previousResult
        }

        override fun logEmptyDetail() {
            onEvent("log-empty")
        }

        override fun finishWithSourceMessage(msg: String) {
            finishMessages.add(msg)
            onEvent("finish:$msg")
        }

        override fun target(): DetailLoadTarget =
            DetailLoadTarget(vodId, sourceKey, vodName, vodPicture, info)

        override fun assignTarget(vodId: String, sourceKey: String) {
            this.vodId = vodId
            this.sourceKey = sourceKey
            firstSourceKey = sourceKey
            onEvent("assign:$vodId@$sourceKey")
        }

        override fun refreshCollectState(sourceKey: String, vodId: String) {
            onEvent("refresh-collect:$sourceKey|$vodId")
        }

        override fun publishVodInfo(info: VodInfo?) {
            this.info = info
            if (info != null) published.add(info)
            onEvent("publish:${info?.playFlag}/${info?.playIndex}")
        }

        override fun setPageState(state: DetailPageState) {
            page = state
            onEvent("page:$state")
        }

        override fun bumpRevision() {
            revision += 1
            onEvent("bump")
        }

        override fun updateSourceKey(sourceKey: String) {
            this.sourceKey = sourceKey
            onEvent("source-key:$sourceKey")
        }

        override fun updateVodName(name: String?) {
            vodName = name ?: vodName
            onEvent("vod-name:$vodName")
        }

        override fun toast(message: String) {
            toasts.add(message)
            onEvent("toast:$message")
        }
    }

    private class FlowHarness(
        sources: List<DetailSearchSource> = listOf(
            DetailSearchSource("A", "站点A", true),
            DetailSearchSource("B", "站点B", true),
            DetailSearchSource("C", "站点C", true),
        ),
        initialInfo: VodInfo? = null,
        initialVodName: String = "Alpha",
    ) {
        val scope = TestScope()
        val events = ArrayList<String>()
        val gateway = FakeGateway()
        val directory = FakeDirectory(sources)
        val history = FakeHistory()
        val search = FakeSearch()
        val host = FlowHost().apply {
            vodId = "vod"
            sourceKey = "A"
            firstSourceKey = "A"
            vodName = initialVodName
            info = initialInfo
        }
        private var generation = 0
        val coordinator = DetailSourceSwitchCoordinator(
            scope = scope,
            search = search,
            directory = directory,
            host = host,
            nextSearchGeneration = { ++generation },
        )
        val loader = DetailLoadCoordinator(
            scope = scope,
            gateway = gateway,
            directory = directory,
            history = history,
            source = coordinator,
            host = host,
            noPlayableText = { "no-playable" },
            ioContext = StandardTestDispatcher(scope.testScheduler),
        )

        init {
            host.loader = loader
            gateway.onEvent = { events.add(it) }
            history.onEvent = { events.add(it) }
            search.onEvent = { events.add(it) }
            host.onEvent = { events.add(it) }
            scope.runCurrent()
        }

        fun load(vid: String = "vod", key: String = "A") {
            loader.load(vid, key)
            scope.runCurrent()
        }

        fun emit(xml: AbsXml?) {
            gateway.emit(xml)
            scope.runCurrent()
        }

        fun advance(ms: Long) {
            scope.advanceTimeBy(ms)
            scope.runCurrent()
        }
    }

    private fun video(
        id: String = "vod",
        sourceKey: String = "A",
        name: String? = "Alpha",
        pic: String? = null,
        lines: List<Pair<String, List<String>>> = listOf(
            "线路A" to listOf("第1集", "第2集", "第3集"),
        ),
    ): Movie.Video = Movie.Video().apply {
        this.id = id
        this.name = name
        this.pic = pic
        this.sourceKey = sourceKey
        if (lines.isNotEmpty()) {
            urlBean = Movie.Video.UrlBean().apply {
                infoList = lines.map { (flag, episodes) ->
                    Movie.Video.UrlBean.UrlInfo().apply {
                        this.flag = flag
                        this.urls = episodes.joinToString("#")
                        beanList = episodes.mapIndexed { index, ep ->
                            Movie.Video.UrlBean.UrlInfo.InfoBean(ep, "url-$index")
                        }.toMutableList()
                    }
                }.toMutableList()
            }
        }
    }

    private fun detailXml(
        sourceKey: String,
        token: Int?,
        videos: List<Movie.Video>,
        msg: String? = null,
    ): AbsXml = AbsXml().apply {
        this.sourceKey = sourceKey
        detailToken = token
        this.msg = msg
        movie = Movie().apply {
            videoList = videos.toMutableList()
        }
    }

    private fun playableInfo(
        flag: String = "线路A",
        index: Int = 0,
        sourceKey: String = "A",
        episodes: List<String> = listOf("第1集", "第2集", "第3集"),
    ): VodInfo = VodInfo(
        id = "vod",
        name = "Alpha",
        sourceKey = sourceKey,
        playFlag = flag,
        playIndex = index,
        seriesFlags = arrayListOf(VodInfo.VodSeriesFlag(flag)),
        seriesMap = linkedMapOf(
            flag to episodes.map { VodInfo.VodSeries(it, "url-$it") }.toMutableList(),
        ),
    )

    @Test
    fun staleAndMismatchedResponsesAreIgnored() {
        val h = Harness()
        h.load("vod", "A")
        h.events.clear()

        h.emit(detailXml("A", 0, listOf(video("vod", "A"))))
        h.emit(detailXml("A", null, listOf(video("vod", "A"))))
        h.emit(detailXml("A", 2, listOf(video("vod", "A"))))
        h.emit(detailXml("B", 1, listOf(video("vod", "B"))))

        assertTrue(h.host.published.isEmpty())
        assertTrue(h.events.none { it.startsWith("publish") || it.startsWith("page:") || it.startsWith("content-ready") })

        h.emit(detailXml("A", 1, listOf(video("vod", "A"))))
        assertEquals(1, h.host.published.size)
        assertEquals(DetailPageState.Ready, h.host.page)
        assertTrue(h.events.contains("content-ready:线路A/0:true"))
    }

    @Test
    fun oldBuildResultDoesNotOverwriteNewResult() {
        val h = Harness()
        val firstRead = CompletableDeferred<VodInfo?>()
        h.history.pending.add(firstRead)
        h.load("vod", "A")
        h.events.clear()

        h.emit(detailXml("A", 1, listOf(video("vod", "A", name = "First"))))
        assertTrue(h.host.published.isEmpty())

        h.emit(detailXml("A", 1, listOf(video("vod", "A", name = "Second"))))
        assertEquals(listOf("Second"), h.host.published.map { it.name })

        firstRead.complete(playableInfo(flag = "线路A", index = 2, sourceKey = "A"))
        h.scope.runCurrent()
        assertEquals(listOf("Second"), h.host.published.map { it.name })
        assertEquals(1, h.events.count { it.startsWith("publish") })
        assertEquals(1, h.events.count { it.startsWith("content-ready") })
    }

    @Test
    fun oldBuildResultIsIgnoredAfterTargetChanges() {
        val h = Harness()
        val pending = CompletableDeferred<VodInfo?>()
        h.history.pending.add(pending)
        h.load("vod", "A")
        h.events.clear()

        h.emit(detailXml("A", 1, listOf(video("vod", "A"))))
        h.load("vod2", "B")
        pending.complete(playableInfo())
        h.scope.runCurrent()

        assertTrue(h.host.published.isEmpty())
        assertTrue(h.events.none { it.startsWith("publish") })
    }

    @Test
    fun retryOnceFiresAfter700msOnlyForSameTarget() {
        val h = Harness()
        h.load("vod", "A")
        h.events.clear()

        assertTrue(h.loader.retryDetailOnce("empty-detail"))
        assertFalse(h.loader.retryDetailOnce("empty-detail"))
        h.advance(699)
        assertEquals(1, h.gateway.requests.size)
        assertTrue(h.gateway.invalidated.isEmpty())

        h.advance(1)
        assertEquals(2, h.gateway.requests.size)
        assertEquals(listOf("A|vod"), h.gateway.invalidated)
        val retry = h.gateway.requests.last()
        assertEquals("A", retry.sourceKey)
        assertEquals("vod", retry.vodId)
        assertFalse(retry.fallback)
        assertEquals(2, retry.requestToken)
        assertEquals(1, h.events.count { it.startsWith("load-started:A") })
        assertEquals(2, h.host.collectRefreshes.size)
    }

    @Test
    fun retryIsSkippedWhenTargetChangesBeforeDelay() {
        val h = Harness()
        h.load("vod", "A")
        assertTrue(h.loader.retryDetailOnce("empty-detail"))

        h.load("vod2", "B")
        assertEquals(2, h.gateway.requests.size)
        h.advance(700)

        assertEquals(2, h.gateway.requests.size)
        assertTrue(h.gateway.invalidated.isEmpty())
    }

    @Test
    fun cancelRetryKeepsMarkerAndClearAllowsAnotherRetry() {
        val h = Harness()
        h.load("vod", "A")
        assertTrue(h.loader.retryDetailOnce("empty-detail"))
        h.loader.cancelRetry()
        h.advance(700)
        assertEquals(1, h.gateway.requests.size)
        assertFalse(h.loader.retryDetailOnce("empty-detail"))

        h.loader.clearRetryTarget()
        assertTrue(h.loader.retryDetailOnce("empty-detail"))
        h.advance(700)
        assertEquals(2, h.gateway.requests.size)
    }

    @Test
    fun normalLoadOrderAndUnloadableTarget() {
        val h = Harness()
        h.load("vod", "A", force = true)
        assertEquals(
            listOf(
                "assign:vod@A",
                "load-started:A",
                "refresh-collect:A|vod",
                "invalidate:A|vod",
                "page:Loading",
                "get:A|vod|false|1",
            ),
            h.events,
        )
        assertEquals(1, h.gateway.requests.single().requestToken)

        val u = Harness(sources = emptyList())
        u.load("vod", "missing")
        assertEquals(
            listOf(
                "assign:vod@missing",
                "load-started:missing",
                "refresh-collect:missing|vod",
                "unavailable",
            ),
            u.events,
        )
        assertTrue(u.gateway.requests.isEmpty())
        assertTrue(u.gateway.invalidated.isEmpty())
        assertTrue(u.events.none { it.startsWith("page:") })
    }

    @Test
    fun fallbackCandidateReusesCurrentTokenWithoutUnloadableCheck() {
        val h = Harness(
            sources = listOf(
                DetailSearchSource("A", "站点A", true),
                DetailSearchSource("B", "站点B", true),
            ),
        )
        h.load("vod", "A")
        h.events.clear()
        h.directory.sources.remove("B")

        h.loader.loadFallbackCandidate("id-b", "B")
        h.scope.runCurrent()

        assertEquals(
            listOf(
                "assign:id-b@B",
                "refresh-collect:B|id-b",
                "get:B|id-b|true|1",
            ),
            h.events,
        )
        assertTrue(h.gateway.invalidated.isEmpty())
        assertTrue(h.host.published.isEmpty())

        h.emit(detailXml("B", 1, listOf(video("id-b", "B"))))
        assertEquals(1, h.host.published.size)
        assertEquals("id-b", h.host.published.single().id)
    }

    @Test
    fun bumpRequestTokenInvalidatesOldResponseWithoutGatewayCalls() {
        val h = Harness()
        h.load("vod", "A")
        h.load("vod-b", "B")
        h.events.clear()

        h.loader.bumpRequestToken()
        assertTrue(h.events.isEmpty())

        h.emit(detailXml("B", 2, listOf(video("vod-b", "B"))))
        assertTrue(h.host.published.isEmpty())

        h.emit(detailXml("B", 3, listOf(video("vod-b", "B"))))
        assertEquals(1, h.host.published.size)
        assertEquals("vod-b", h.host.published.single().id)
    }

    @Test
    fun resultBuildRestoresSelectionBeforePublishAndContentReady() {
        val h = Harness(initialInfo = playableInfo(flag = "线路A", index = 0, sourceKey = "A"))
        h.history.record = playableInfo(flag = "线路B", index = 2, sourceKey = "A").copy(playerCfg = "cfg")
        h.source.restored = { "线路B" to 1 }
        h.load("vod", "A")
        h.events.clear()

        val lines = listOf(
            "线路A" to listOf("第1集", "第2集", "第3集"),
            "线路B" to listOf("第1集", "第2集", "第3集"),
        )
        h.emit(detailXml("A", 1, listOf(video("vod", "A", lines = lines))))

        assertEquals(
            listOf(
                "accepted",
                "source-key:A",
                "history:A|vod",
                "restored-selection",
                "reset-built",
                "publish:线路B/1",
                "content-ready:线路B/1:true",
                "vod-name:Alpha",
                "page:Ready",
                "bump",
            ),
            h.events,
        )
        val restoredInput = h.source.restoredCalls.single()
        assertEquals("线路A", restoredInput.playFlag)
        assertEquals(0, restoredInput.playIndex)
        val info = h.host.published.single()
        assertEquals("线路B", info.playFlag)
        assertEquals(1, info.playIndex)
        assertEquals("cfg", info.playerCfg)
        assertEquals("A", info.sourceKey)
    }

    @Test
    fun noPlayableLineRetriesBeforeToast() {
        val h = Harness()
        h.load("vod", "A")
        h.events.clear()

        h.emit(detailXml("A", 1, listOf(video("vod", "A", lines = emptyList()))))
        assertTrue(h.host.toasts.isEmpty())
        assertEquals(1, h.gateway.requests.size)
        assertEquals(1, h.host.published.size)
        assertEquals(DetailPageState.Ready, h.host.page)

        h.advance(699)
        assertEquals(1, h.gateway.requests.size)
        h.advance(1)
        assertEquals(2, h.gateway.requests.size)
        assertEquals(2, h.gateway.requests.last().requestToken)

        h.emit(detailXml("A", 2, listOf(video("vod", "A", lines = emptyList()))))
        assertEquals(listOf("no-playable"), h.host.toasts)
        assertEquals(2, h.host.published.size)
        assertTrue(h.events.indexOfFirst { it.startsWith("publish") } < h.events.indexOf("toast:no-playable"))

        h.advance(700)
        assertEquals(2, h.gateway.requests.size)
    }

    @Test
    fun emptyDetailRetriesOnceThenEntersEmpty() {
        val h = FlowHarness()
        h.load("vod", "A")
        assertEquals(1, h.gateway.requests.size)
        h.events.clear()

        h.emit(detailXml("A", 1, emptyList()))
        assertEquals(DetailPageState.Loading, h.host.page)
        assertTrue(h.host.emptyMessages.isEmpty())
        assertEquals(1, h.gateway.requests.size)

        h.advance(699)
        assertEquals(1, h.gateway.requests.size)
        h.advance(1)
        assertEquals(2, h.gateway.requests.size)
        assertEquals(listOf("A|vod"), h.gateway.invalidated)

        h.emit(detailXml("A", 2, emptyList()))
        assertEquals(1, h.host.emptyMessages.size)
        assertNull(h.host.emptyMessages.single())
        assertEquals(DetailPageState.Empty(null), h.host.page)
        assertTrue(h.events.contains("log-empty"))
        assertTrue(h.host.toasts.isEmpty())

        h.advance(700)
        assertEquals(2, h.gateway.requests.size)
    }

    @Test
    fun emptyCandidateRetriesOnceThenMovesToNextCandidate() {
        val h = FlowHarness(
            sources = listOf(
                DetailSearchSource("A", "站点A", true),
                DetailSearchSource("B", "站点B", true),
                DetailSearchSource("C", "站点C", true),
            ),
        )
        h.load("vod", "A")
        h.coordinator.startSourceSearch()
        h.scope.runCurrent()
        val token = h.search.requests.first().token
        h.search.emit("A", token, "Alpha", "a")
        h.search.emit("B", token, "Alpha", "id-b")
        h.search.emit("C", token, "Alpha", "id-c")
        h.scope.runCurrent()

        assertTrue(h.coordinator.startFallbackAfterLinesExhausted())
        h.scope.runCurrent()
        assertEquals(2, h.gateway.requests.size)
        val candidateB = h.gateway.requests.last()
        assertEquals("B", candidateB.sourceKey)
        assertEquals("id-b", candidateB.vodId)
        assertTrue(candidateB.fallback)
        assertEquals(1, candidateB.requestToken)

        h.emit(detailXml("B", 1, emptyList()))
        assertEquals(2, h.gateway.requests.size)
        assertTrue(h.gateway.invalidated.isEmpty())

        h.advance(699)
        assertEquals(2, h.gateway.requests.size)
        h.advance(1)
        assertEquals(3, h.gateway.requests.size)
        val retryB = h.gateway.requests.last()
        assertEquals("B", retryB.sourceKey)
        assertEquals("id-b", retryB.vodId)
        assertFalse(retryB.fallback)
        assertEquals(2, retryB.requestToken)
        assertEquals(listOf("B|id-b"), h.gateway.invalidated)

        h.emit(detailXml("B", 2, emptyList()))
        assertEquals(4, h.gateway.requests.size)
        val candidateC = h.gateway.requests.last()
        assertEquals("C", candidateC.sourceKey)
        assertEquals("id-c", candidateC.vodId)
        assertTrue(candidateC.fallback)
        assertEquals(2, candidateC.requestToken)
        assertEquals(2, h.gateway.requests.count { it.sourceKey == "B" })
        assertEquals(1, h.gateway.requests.count { it.sourceKey == "C" })
    }

    @Test
    fun sourceErrorMessageRestoresPreviousTargetOrFinishesPage() {
        val restore = FlowHarness()
        restore.host.previousResult = true
        restore.load("vod", "A")
        restore.events.clear()

        restore.emit(detailXml("A", 1, emptyList(), msg = "源挂了"))
        assertTrue(restore.events.contains("restore-previous:源挂了"))
        assertTrue(restore.host.emptyMessages.isEmpty())
        assertTrue(restore.host.finishMessages.isEmpty())
        assertTrue(restore.host.toasts.isEmpty())

        val finish = FlowHarness()
        finish.load("vod", "A")
        finish.events.clear()

        finish.emit(detailXml("A", 1, emptyList(), msg = "源挂了"))
        assertEquals(listOf("源挂了"), finish.host.finishMessages)
        assertTrue(finish.events.contains("finish:源挂了"))
        assertTrue(finish.host.emptyMessages.isEmpty())
    }

    @Test
    fun sourceErrorWithVideoListNotifiesAndEntersEmpty() {
        val h = FlowHarness()
        h.load("vod", "A")
        h.events.clear()

        h.emit(detailXml("A", 1, listOf(video("vod", "A")), msg = "源挂了"))

        assertEquals(listOf(DetailSourceNotice.SourceMessage("源挂了")), h.host.notices)
        assertEquals(1, h.host.emptyMessages.size)
        assertEquals("源挂了", h.host.emptyMessages.single())
        assertTrue(h.host.published.isEmpty())
        assertTrue(h.host.finishMessages.isEmpty())
    }

    @Test
    fun rollbackRestoresContentAndLateResultsCannotOverwrite() {
        val h = FlowHarness(initialInfo = playableInfo(flag = "线路A", index = 0, sourceKey = "A"))
        h.load("vod", "A")
        h.events.clear()

        h.coordinator.switchSource(
            Movie.Video().apply {
                id = "id-b"
                sourceKey = "B"
                name = "Beta"
            },
        )
        h.scope.runCurrent()
        assertEquals(2, h.gateway.requests.size)
        val bLoad = h.gateway.requests.last()
        assertEquals("B", bLoad.sourceKey)
        assertEquals("id-b", bLoad.vodId)
        assertEquals(2, bLoad.requestToken)

        val pending = CompletableDeferred<VodInfo?>()
        h.history.pending.add(pending)
        h.emit(
            detailXml(
                "B",
                2,
                listOf(
                    video(
                        "id-b",
                        "B",
                        name = "Beta",
                        lines = listOf("线路A" to listOf("第1集")),
                    ),
                ),
            ),
        )
        assertTrue(h.host.published.isEmpty())

        h.emit(detailXml("B", 2, emptyList(), msg = "失败"))
        assertEquals("A", h.host.sourceKey)
        assertEquals("A", h.host.firstSourceKey)
        assertEquals("vod", h.host.vodId)
        assertEquals("Alpha", h.host.vodName)
        assertEquals(1, h.host.published.size)
        assertEquals("A", h.host.published.single().sourceKey)
        assertEquals(DetailPageState.Ready, h.host.page)
        assertEquals(listOf(DetailSourceNotice.SwitchFailed("失败")), h.host.notices)
        assertTrue(h.events.contains("rollback-finish:false"))

        pending.complete(playableInfo(flag = "线路A", index = 2, sourceKey = "B"))
        h.scope.runCurrent()
        assertEquals(1, h.host.published.size)
        assertEquals("A", h.host.info?.sourceKey)
        assertEquals("A", h.host.sourceKey)

        h.emit(detailXml("B", 2, listOf(video("id-b", "B", name = "Beta"))))
        assertEquals(1, h.host.published.size)
        assertEquals("A", h.host.sourceKey)
    }

    @Test
    fun contentReadyStartsSourceSearchAfterPublish() {
        val h = FlowHarness()
        h.load("vod", "A")
        h.events.clear()

        h.emit(detailXml("A", 1, listOf(video("vod", "A"))))

        assertEquals(1, h.host.published.size)
        assertTrue(h.search.requests.isNotEmpty())
        val publishIndex = h.events.indexOfFirst { it.startsWith("publish") }
        val searchIndex = h.events.indexOfFirst { it.startsWith("search:") }
        assertTrue(publishIndex >= 0)
        assertTrue(searchIndex > publishIndex)
    }
}
