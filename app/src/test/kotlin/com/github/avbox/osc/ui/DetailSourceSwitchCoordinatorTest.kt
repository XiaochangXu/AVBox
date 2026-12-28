package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailSourceSwitchCoordinatorTest {

    private data class SearchRequest(val sourceKey: String, val title: String, val token: String)

    private class FakeSearch : DetailSearchGateway {
        override val results = MutableSharedFlow<AbsXml?>(extraBufferCapacity = 32)
        val requests = ArrayList<SearchRequest>()
        var cancelCount = 0

        override fun getSearch(sourceKey: String, title: String, token: String) {
            requests.add(SearchRequest(sourceKey, title, token))
        }

        override fun cancelSearch() {
            cancelCount += 1
        }

        fun emit(sourceKey: String, token: String, title: String, vararg ids: String, key: String = sourceKey) {
            val videoList = ids.map { id ->
                Movie.Video().apply {
                    this.id = id
                    this.name = title
                    this.sourceKey = key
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

        fun emitRaw(xml: AbsXml?) {
            check(results.tryEmit(xml))
        }
    }

    private class FakeHost(
        var current: DetailSourceContent,
        var pageReady: Boolean = true,
    ) : DetailSourceHost {
        val events = ArrayList<String>()
        val notices = ArrayList<DetailSourceNotice>()
        var emptyMessages = ArrayList<String?>()
        var retryResult = false
        var previousResult = false
        val retryReasons = ArrayList<String>()

        override fun content(): DetailSourceContent = current

        override fun loadDetail(vodId: String, sourceKey: String) {
            events.add("load:$vodId@$sourceKey")
        }

        override fun loadFallbackCandidate(vodId: String, sourceKey: String) {
            current = current.copy(vodId = vodId, sourceKey = sourceKey, firstSourceKey = sourceKey)
            events.add("fallback:$vodId@$sourceKey")
        }

        override fun cancelFallbackRequest() {
            events.add("cancel-fallback")
        }

        override fun cancelDetailRetry() {
            events.add("cancel-retry")
        }

        override fun clearDetailRetryTarget() {
            events.add("clear-retry-target")
        }

        override fun stopPlaybackForSourceSwitch() {
            events.add("stop")
        }

        override fun updateCandidateDisplay(name: String?, picture: String?) {
            current = current.copy(
                vodName = name ?: current.vodName,
                vodPicture = picture ?: current.vodPicture,
            )
            events.add("display")
        }

        override fun restoreStash(stash: DetailSourceStash) {
            current = current.copy(
                vodId = stash.vodId,
                sourceKey = stash.sourceKey,
                firstSourceKey = stash.firstSourceKey,
                vodName = stash.vodName,
                vodPicture = stash.vodPicture,
                info = stash.info,
            )
            events.add("restore")
        }

        override fun finishRollback(wasPlaying: Boolean) {
            events.add("rollback-finish:$wasPlaying")
        }

        override fun notify(notice: DetailSourceNotice) {
            notices.add(notice)
        }

        override fun enterEmpty(msg: String?) {
            emptyMessages.add(msg)
            events.add("empty")
        }

        override fun isPageReady(): Boolean = pageReady

        override fun retryDetailOnce(reason: String): Boolean {
            retryReasons.add(reason)
            return retryResult
        }

        override fun restorePreviousTarget(reason: String?): Boolean = previousResult

        override fun logEmptyDetail() {
            events.add("log-empty")
        }

        override fun finishWithSourceMessage(msg: String) {
            events.add("finish:$msg")
        }
    }

    private class FakeDirectory(initial: List<DetailSearchSource>) : DetailSourceDirectory {
        var sources = LinkedHashMap<String, DetailSearchSource>().apply {
            initial.forEach { put(it.key, it) }
        }

        override fun searchSources(): List<DetailSearchSource> = sources.values.toList()

        override fun source(key: String): DetailSearchSource? = sources[key]
    }

    private class Harness(
        sourceKey: String = "A",
        info: VodInfo? = null,
        sources: List<DetailSearchSource> = emptyList(),
    ) {
        val scope = TestScope()
        val gateway = FakeSearch()
        val directory = FakeDirectory(sources)
        val host = FakeHost(
            DetailSourceContent(
                vodId = "vod",
                sourceKey = sourceKey,
                firstSourceKey = sourceKey,
                vodName = "Alpha",
                vodPicture = "",
                info = info,
                fullScreen = false,
            ),
        )
        private var generation = 0
        val coordinator = DetailSourceSwitchCoordinator(
            scope = scope,
            search = gateway,
            directory = directory,
            host = host,
            nextSearchGeneration = { ++generation },
        ).also { scope.runCurrent() }

        fun startSearch(): SearchRequest {
            coordinator.startSourceSearch()
            scope.runCurrent()
            return gateway.requests.last()
        }

        fun finishSearch(vararg requests: SearchRequest) {
            requests.forEach { gateway.emit(it.sourceKey, it.token, it.title, "id-${it.sourceKey}") }
            scope.runCurrent()
        }
    }

    private fun playableInfo(
        flag: String = "线路A",
        series: List<VodInfo.VodSeries> = listOf(VodInfo.VodSeries("第1集"), VodInfo.VodSeries("第2集")),
        index: Int = 0,
    ): VodInfo = VodInfo(
        id = "vod",
        name = "Alpha",
        sourceKey = "A",
        playFlag = flag,
        playIndex = index,
        seriesFlags = arrayListOf(VodInfo.VodSeriesFlag(flag)),
        seriesMap = linkedMapOf(flag to series.toMutableList()),
    )

    @Test
    fun searchKeepsOnlyCurrentExactUnusedCandidatesAndDedupes() {
        val h = Harness(
            sources = listOf(
                DetailSearchSource("B", "站点B", true),
                DetailSearchSource("C", "站点C", true),
            ),
        )
        h.coordinator.onLoadStarted("A")
        val request = h.startSearch()
        assertEquals("detail_1", request.token)

        h.gateway.emitRaw(h.result(sourceKey = "B", token = "detail-other", title = "Alpha", ids = listOf("stale")))
        h.gateway.emit("B", "detail_1", "Alpha", "good")
        h.gateway.emit("B", "detail_1", "Alpha", "good")
        h.gateway.emit("B", "detail_1", "Alpha", "wrong", "good")
        h.gateway.emit("A", "detail_1", "Alpha", "used")
        h.scope.runCurrent()

        val chips = h.coordinator.sourceChips.value
        assertEquals(listOf(DetailViewModel.SourceChip("B", "站点B")), chips)
        assertNotNull(h.coordinator.candidateForKey("B"))
        assertNull(h.coordinator.candidateForKey("C"))

        h.coordinator.cancelInFlightContent()
        h.coordinator.resetContentState()
        h.gateway.emit("B", "detail_1", "Alpha", "late")
        h.scope.runCurrent()
        assertTrue(h.coordinator.sourceChips.value.isEmpty())
        assertNull(h.coordinator.candidateForKey("B"))
    }

    private fun Harness.result(sourceKey: String, token: String, title: String, ids: List<String>): AbsXml =
        AbsXml().apply {
            this.sourceKey = sourceKey
            searchToken = token
            movie = Movie().apply {
                videoList = ids.map { id ->
                    Movie.Video().apply {
                        this.id = id
                        this.name = title
                        this.sourceKey = sourceKey
                    }
                }.toMutableList()
            }
        }

    @Test
    fun cancelInFlightContentCancelsGatewaySearchAndDropsLateResults() {
        val h = Harness(
            sources = listOf(DetailSearchSource("B", "站点B", true)),
        )
        val request = h.startSearch()
        assertEquals(0, h.gateway.cancelCount)
        assertTrue(h.coordinator.sourcesSearching.value)

        h.coordinator.cancelInFlightContent()
        assertEquals(1, h.gateway.cancelCount)

        h.gateway.emit(request.sourceKey, request.token, request.title, "late")
        h.scope.runCurrent()
        assertTrue(h.coordinator.sourceChips.value.isEmpty())
    }

    @Test
    fun searchHonorsConcurrencyLimit() {
        val h = Harness(
            sources = (1..7).map { DetailSearchSource("S$it", "源$it", true) },
        )
        val request = h.startSearch()
        assertEquals(6, h.gateway.requests.size)
        val first = h.gateway.requests.first()
        h.gateway.emit(first.sourceKey, request.token, "Alpha")
        h.scope.runCurrent()
        assertEquals(7, h.gateway.requests.size)
        assertEquals(request.token, h.gateway.requests.last().token)
    }

    @Test
    fun fallbackSkipsUnchangeableSourceAndTimesOutToNext() {
        val h = Harness(
            info = playableInfo(),
            sources = listOf(
                DetailSearchSource("A", "A", true),
                DetailSearchSource("B", "站点B", true),
                DetailSearchSource("C", "站点C", false),
            ),
        )
        h.coordinator.onLoadStarted("A")
        val request = h.startSearch()
        h.gateway.emit("A", request.token, "Alpha", "a")
        h.gateway.emit("B", request.token, "Alpha", "b")
        h.gateway.emit("C", request.token, "Alpha", "c")
        h.scope.runCurrent()
        assertFalse(h.coordinator.sourcesSearching.value)

        assertTrue(h.coordinator.startFallbackAfterLinesExhausted())
        assertEquals("fallback:b@B", h.host.events.last { it.startsWith("fallback:") })

        h.scope.advanceTimeBy(6000)
        h.scope.runCurrent()

        assertEquals(1, h.host.events.count { it == "fallback:b@B" })
        assertEquals(0, h.host.events.count { it.startsWith("fallback:c@") })
        assertEquals(1, h.host.events.count { it == "cancel-fallback" })
        assertTrue(h.host.emptyMessages.isEmpty())
    }

    @Test
    fun acceptedCandidateCancelsTimeoutAndNeverTimesOut() {
        val h = Harness(
            info = playableInfo(),
            sources = listOf(
                DetailSearchSource("A", "A", true),
                DetailSearchSource("B", "站点B", true),
            ),
        )
        h.coordinator.onLoadStarted("A")
        val request = h.startSearch()
        h.gateway.emit("B", request.token, "Alpha", "b")
        h.scope.runCurrent()

        h.coordinator.startFallbackAfterLinesExhausted()
        h.coordinator.onCandidateDetailAccepted()
        h.scope.advanceTimeBy(6000)
        h.scope.runCurrent()

        assertEquals(listOf("站点B"), h.host.notices.filterIsInstance<DetailSourceNotice.CandidateSwitched>().map { it.sourceName })
        assertEquals(0, h.host.events.count { it == "cancel-fallback" })
    }

    @Test
    fun waitingForSearchDefersFinishingUntilResultArrives() {
        val h = Harness(
            info = playableInfo(),
            sources = listOf(
                DetailSearchSource("A", "A", true),
                DetailSearchSource("B", "站点B", true),
            ),
        )
        h.coordinator.onLoadStarted("A")
        val request = h.startSearch()

        h.coordinator.startFallbackAfterLinesExhausted()
        assertTrue(h.host.emptyMessages.isEmpty())
        assertEquals(0, h.host.events.count { it.startsWith("fallback:") })

        h.gateway.emit("B", request.token, "Alpha", "b")
        h.scope.runCurrent()

        assertEquals(1, h.host.events.count { it == "fallback:b@B" })
        assertTrue(h.host.emptyMessages.isEmpty())
    }

    @Test
    fun manualSwitchRollsBackToPlayableSnapshotAndResumesOnlyWhenFullscreen() {
        val original = playableInfo().copy(name = "Alpha")
        val h = Harness(info = original)
        h.host.current = h.host.current.copy(fullScreen = true, firstSourceKey = "FIRST")
        h.coordinator.onLoadStarted("A")

        h.coordinator.switchSource(
            Movie.Video().apply {
                id = "other"
                sourceKey = "B"
                name = "Beta"
            },
        )
        val beforeRollback = h.host.events.size
        assertTrue(h.coordinator.onDetailSourceError("失败了"))

        val rollbackEvents = h.host.events.drop(beforeRollback)
        assertEquals(
            listOf("restore", "cancel-retry", "rollback-finish:true"),
            rollbackEvents,
        )
        assertEquals("A", h.host.current.sourceKey)
        assertEquals("vod", h.host.current.vodId)
        assertEquals("FIRST", h.host.current.firstSourceKey)
        assertEquals("Alpha", h.host.current.vodName)
        assertEquals(
            listOf("stop", "clear-retry-target", "display", "cancel-retry", "load:other@B"),
            h.host.events.take(beforeRollback),
        )
        assertEquals(listOf(DetailSourceNotice.SwitchFailed("失败了")), h.host.notices)
    }

    @Test
    fun sourceFailureWithoutRollbackEmptiesWithMessage() {
        val h = Harness(info = null)
        h.coordinator.onDetailSourceError("接口坏了")
        assertEquals(listOf(DetailSourceNotice.SourceMessage("接口坏了")), h.host.notices)
        assertEquals(listOf("接口坏了"), h.host.emptyMessages)
    }

    @Test
    fun exhaustedFallbackKeepsReadyDetailInsteadOfEmptyingIt() {
        val h = Harness(
            info = playableInfo(),
            sources = listOf(DetailSearchSource("A", "A", true)),
        )
        h.coordinator.onLoadStarted("A")
        val request = h.startSearch()
        h.gateway.emit(request.sourceKey, request.token, "Alpha", "a")
        h.scope.runCurrent()
        h.host.pageReady = false

        h.coordinator.startFallbackAfterLinesExhausted()

        assertTrue(h.host.emptyMessages.isEmpty())
        assertTrue(h.host.notices.isEmpty())
    }

    @Test
    fun emptyCandidateRetriesBeforeMovingToNext() {
        val h = Harness(
            info = playableInfo(),
            sources = listOf(
                DetailSearchSource("A", "A", true),
                DetailSearchSource("B", "站点B", true),
                DetailSearchSource("C", "站点C", true),
            ),
        )
        h.coordinator.onLoadStarted("A")
        val request = h.startSearch()
        h.gateway.emit("A", request.token, "Alpha", "a")
        h.gateway.emit("B", request.token, "Alpha", "b")
        h.gateway.emit("C", request.token, "Alpha", "c")
        h.scope.runCurrent()
        h.coordinator.startFallbackAfterLinesExhausted()
        assertEquals(1, h.host.events.count { it == "fallback:b@B" })

        h.host.retryResult = true
        h.coordinator.onDetailResultEmpty("", sourceError = false)
        assertEquals(listOf("empty-candidate"), h.host.retryReasons)
        assertEquals(0, h.host.events.count { it == "fallback:c@C" })

        h.host.retryResult = false
        h.coordinator.onDetailResultEmpty("", sourceError = false)
        assertEquals(listOf("empty-candidate", "empty-candidate"), h.host.retryReasons)
        assertEquals(1, h.host.events.count { it == "fallback:c@C" })
    }

    @Test
    fun sourceMessageRestoresPreviousTargetBeforeFinishingPage() {
        val h = Harness(info = null)
        h.host.previousResult = true
        h.coordinator.onDetailResultEmpty("源挂了", sourceError = true)
        assertTrue(h.host.notices.isEmpty())
        assertTrue(h.host.emptyMessages.isEmpty())
        assertTrue(h.host.events.none { it.startsWith("finish:") })
    }

    @Test
    fun rollbackFromInlineDoesNotResumePlayback() {
        val h = Harness(info = playableInfo())
        h.host.current = h.host.current.copy(fullScreen = false)
        h.coordinator.switchSource(
            Movie.Video().apply {
                id = "other"
                sourceKey = "B"
            },
        )
        h.coordinator.onDetailSourceError("失败")
        assertTrue(h.host.events.contains("rollback-finish:false"))
        assertFalse(h.host.events.contains("rollback-finish:true"))
    }

    @Test
    fun restoredSelectionPrefersSameLineThenMatchingEpisodeName() {
        val h = Harness(info = playableInfo(index = 1))
        h.coordinator.switchSource(
            Movie.Video().apply {
                id = "next"
                sourceKey = "B"
            },
        )
        val sameFlag = playableInfo(
            flag = "线路B",
            series = listOf(VodInfo.VodSeries("第1集"), VodInfo.VodSeries("第2集")),
        )
        assertEquals("线路B" to 1, h.coordinator.restoredSelection(sameFlag))

        val moved = VodInfo(
            name = "Alpha",
            playFlag = "线路B",
            playIndex = 0,
            seriesFlags = arrayListOf(VodInfo.VodSeriesFlag("线路B"), VodInfo.VodSeriesFlag("线路C")),
            seriesMap = linkedMapOf(
                "线路B" to mutableListOf(VodInfo.VodSeries("无关一"), VodInfo.VodSeries("无关二")),
                "线路C" to mutableListOf(VodInfo.VodSeries("无关"), VodInfo.VodSeries("第2集")),
            ),
        )
        assertEquals("线路C" to 1, h.coordinator.restoredSelection(moved))

        val unplayable = VodInfo(
            name = "Alpha",
            playFlag = "线路B",
            seriesFlags = arrayListOf(VodInfo.VodSeriesFlag("线路B")),
            seriesMap = linkedMapOf("线路B" to mutableListOf(VodInfo.VodSeries("无关"))),
        )
        assertEquals("线路B" to 0, h.coordinator.restoredSelection(unplayable))
    }
}
