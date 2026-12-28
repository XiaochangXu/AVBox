package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.VodInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailPlaybackSyncCoordinatorTest {

    private class FakeController : DetailPlaybackControllerPort {
        val active = mutableMapOf<String, Int>()
        val starts = mutableMapOf<String, Int>()
        val selectionFlow = MutableStateFlow<Any?>(Any())
        val qualityFlow = MutableStateFlow<JSONObject?>(null)
        val persistedFlow = MutableStateFlow<String?>(null)
        var vodValue: VodInfo? = null

        override val selection: Flow<Any?> = track("selection", selectionFlow)
        override val quality: Flow<JSONObject?> = track("quality", qualityFlow)
        override val persistedPlayerCfg: Flow<String?> = track("persistedPlayerCfg", persistedFlow)

        private fun <T> track(name: String, upstream: Flow<T>): Flow<T> = flow {
            active[name] = (active[name] ?: 0) + 1
            starts[name] = (starts[name] ?: 0) + 1
            try {
                emitAll(upstream)
            } finally {
                active[name] = (active[name] ?: 1) - 1
            }
        }

        override fun vod(): VodInfo? = vodValue

        fun activeOf(name: String): Int = active[name] ?: 0

        fun startsOf(name: String): Int = starts[name] ?: 0
    }

    private class FakeEngine(val controller: FakeController = FakeController(), val nullController: Boolean = false)

    private class FakeEnginePort(private val now: () -> Long) : DetailPlaybackEnginePort {
        var current: FakeEngine? = null
        val peekTimes = ArrayList<Long>()

        override fun peekEngine(): Any? {
            peekTimes.add(now())
            return current
        }

        override fun controllerOf(engine: Any): DetailPlaybackControllerPort? {
            val e = engine as? FakeEngine ?: return null
            return if (e.nullController) null else e.controller
        }
    }

    private class FakeHistory(private val events: MutableList<String>) : DetailPlaybackSyncHistory {
        val updates = ArrayList<Pair<String, VodInfo>>()

        override fun updateRecord(sourceKey: String, info: VodInfo) {
            updates.add(sourceKey to info)
            events.add("update:$sourceKey:${info.playNote}")
        }
    }

    private class FakeSyncHost(private val events: MutableList<String>) : DetailPlaybackSyncHost {
        var info: VodInfo? = playableInfo(index = 1)
        var sourceKey = "A"
        var vodId = "vod"
        var currentQualityOptions: List<String> = emptyList()
        var currentQualitySelected = 0
        var manualLineSwitchPending = false
        var commitCount = 0
        val committed = ArrayList<VodInfo>()

        override fun info(): VodInfo? = info

        override fun sourceKey(): String = sourceKey

        override fun vodId(): String = vodId

        override fun qualityOptions(): List<String> = currentQualityOptions

        override fun commitVodInfo(info: VodInfo) {
            this.info = info
            commitCount += 1
            committed.add(info)
            events.add("commit:${info.playFlag}/${info.playIndex}")
        }

        override fun setQualityOptions(options: List<String>) {
            currentQualityOptions = options
            events.add("qOptions:${options.joinToString(",")}")
        }

        override fun setQualitySelected(position: Int) {
            currentQualitySelected = position
            events.add("qSelected:$position")
        }

        override fun consumeManualLineSwitch(): Boolean {
            val pending = manualLineSwitchPending
            manualLineSwitchPending = false
            return pending
        }
    }

    private class Harness(
        initialEngine: FakeEngine? = null,
        info: VodInfo? = playableInfo(index = 1),
    ) {
        val scope = TestScope()
        val events = ArrayList<String>()
        val enginePort = FakeEnginePort { scope.testScheduler.currentTime }
        val history = FakeHistory(events)
        val host = FakeSyncHost(events).apply { this.info = info }
        val engine = initialEngine
        private var started = false
        private lateinit var coordinator: DetailPlaybackSyncCoordinator

        init {
            enginePort.current = initialEngine
        }

        fun start(): Harness {
            if (!started) {
                started = true
                coordinator = DetailPlaybackSyncCoordinator(
                    scope = scope,
                    engineSource = enginePort,
                    history = history,
                    host = host,
                )
            }
            scope.runCurrent()
            return this
        }

        fun session() = coordinator.preparePlaySession()

        fun syncMusic() {
            coordinator.syncEpisodeAfterMusicReturn()
            scope.runCurrent()
        }

        fun advance(ms: Long) {
            scope.advanceTimeBy(ms)
            scope.runCurrent()
        }

        fun emitSelection(engine: FakeEngine, playing: VodInfo?) {
            val c = engine.controller
            c.vodValue = playing
            c.selectionFlow.value = Any()
            scope.runCurrent()
        }
    }

    private class RunningCoordinator(
        val scope: TestScope,
        val parent: CoroutineScope,
        val controller: DetailPlaybackSyncCoordinator,
    )

    private fun startInChildScope(h: Harness): RunningCoordinator {
        val parent = CoroutineScope(SupervisorJob() + StandardTestDispatcher(h.scope.testScheduler))
        val c = DetailPlaybackSyncCoordinator(
            scope = parent,
            engineSource = h.enginePort,
            history = h.history,
            host = h.host,
        )
        h.scope.runCurrent()
        return RunningCoordinator(h.scope, parent, c)
    }

    companion object {
        private fun playableInfo(
            flag: String? = "线路A",
            index: Int = 0,
            sourceKey: String = "A",
            id: String = "vod",
            playerCfg: String = "",
            lines: Map<String, List<String>> = mapOf(
                "线路A" to listOf("第1集", "第2集", "第3集"),
                "线路B" to listOf("第1集", "第2集", "第3集"),
            ),
        ): VodInfo {
            val map = LinkedHashMap<String?, MutableList<VodInfo.VodSeries>>()
            val flags = ArrayList<VodInfo.VodSeriesFlag>()
            for ((f, names) in lines) {
                flags.add(VodInfo.VodSeriesFlag(f))
                map[f] = names.map { VodInfo.VodSeries(it, "url-$it") }.toMutableList()
            }
            return VodInfo(
                id = id,
                name = "Alpha",
                sourceKey = sourceKey,
                playFlag = flag,
                playIndex = index,
                seriesFlags = flags,
                seriesMap = map,
                playerCfg = playerCfg,
            )
        }
    }

    @Test
    fun noEnginePollsEvery250msUntilEngineAppears() {
        val e1 = FakeEngine()
        e1.controller.vodValue = null
        val h = Harness(initialEngine = null).start()

        assertEquals(listOf(0L), h.enginePort.peekTimes)
        h.advance(249)
        assertEquals(listOf(0L), h.enginePort.peekTimes)
        h.advance(1)
        assertEquals(listOf(0L, 250L), h.enginePort.peekTimes)
        h.advance(250)
        assertEquals(listOf(0L, 250L, 500L), h.enginePort.peekTimes)

        h.enginePort.current = e1
        h.advance(249)
        assertEquals(0, e1.controller.activeOf("selection"))
        h.advance(1)

        assertEquals(1, e1.controller.activeOf("selection"))
        assertEquals(1, e1.controller.activeOf("quality"))
        assertEquals(1, e1.controller.activeOf("persistedPlayerCfg"))
        val subscribeTime = h.scope.testScheduler.currentTime
        assertEquals(750L, subscribeTime)
        assertEquals(listOf(subscribeTime, subscribeTime), h.enginePort.peekTimes.takeLast(2))
        h.advance(499)
        assertFalse(h.enginePort.peekTimes.contains(subscribeTime + 250))
        assertEquals(subscribeTime, h.enginePort.peekTimes.last())
        h.advance(1)
        assertEquals(subscribeTime + 500, h.enginePort.peekTimes.last())
    }

    @Test
    fun engineWithNullControllerKeeps250msPollingAndDoesNotSubscribe() {
        val broken = FakeEngine(nullController = true)
        val h = Harness(initialEngine = broken).start()
        h.advance(500)
        assertEquals(listOf(0L, 250L, 500L), h.enginePort.peekTimes)

        val healthy = FakeEngine()
        healthy.controller.vodValue = null
        h.enginePort.current = healthy
        h.advance(250)
        assertEquals(1, healthy.controller.activeOf("selection"))
    }

    @Test
    fun sameEngineStaysOn500msWatchWithoutResubscribing() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1, info = playableInfo(index = 1)).start()
        e1.controller.vodValue = playableInfo(index = 1)
        h.emitSelection(e1, playableInfo(index = 2))
        val startsAfterFirst = listOf("selection", "quality", "persistedPlayerCfg").map { e1.controller.startsOf(it) }
        val commitsAfterFirst = h.host.commitCount

        h.advance(2000)

        assertEquals(listOf(1, 1, 1), startsAfterFirst)
        assertEquals(listOf(1, 1, 1), listOf("selection", "quality", "persistedPlayerCfg").map { e1.controller.startsOf(it) })
        assertEquals(listOf(1, 1, 1), listOf("selection", "quality", "persistedPlayerCfg").map { e1.controller.activeOf(it) })
        assertEquals(commitsAfterFirst, h.host.commitCount)
        val t = h.scope.testScheduler.currentTime
        assertFalse(h.enginePort.peekTimes.contains(t - 250))
    }

    @Test
    fun engineSwitchCancelsOldAndSubscribesNewImmediatelyAndIgnoresStaleEngineEvents() {
        val e1 = FakeEngine()
        val e2 = FakeEngine()
        val h = Harness(initialEngine = e1).start()
        e1.controller.vodValue = null
        e2.controller.vodValue = playableInfo(index = 1)
        assertEquals(1, e1.controller.activeOf("selection"))

        h.advance(100)
        h.enginePort.current = e2
        h.advance(399)
        assertEquals(1, e1.controller.activeOf("selection"))
        assertEquals(0, e2.controller.activeOf("selection"))

        h.advance(1)
        assertEquals(0, e1.controller.activeOf("selection"))
        assertEquals(0, e1.controller.activeOf("quality"))
        assertEquals(0, e1.controller.activeOf("persistedPlayerCfg"))
        assertEquals(1, e2.controller.activeOf("selection"))
        assertEquals(1, e2.controller.activeOf("quality"))
        assertEquals(1, e2.controller.activeOf("persistedPlayerCfg"))

        h.events.clear()
        h.host.commitCount = 0
        h.emitSelection(e1, playableInfo(flag = "线路B", index = 2))
        e1.controller.qualityFlow.value = qualityJson("代理", "u1", "原画", "u2")
        e1.controller.persistedFlow.value = "stale-cfg"
        h.scope.runCurrent()

        assertEquals(0, h.host.commitCount)
        assertTrue(h.history.updates.isEmpty())
        assertTrue(h.host.currentQualityOptions.isEmpty())
        assertEquals(playableInfo(index = 1).playFlag, h.host.info?.playFlag)

        h.emitSelection(e2, playableInfo(flag = "线路A", index = 2))
        assertEquals(1, h.host.commitCount)
        assertEquals(2, h.host.info?.playIndex)
    }

    @Test
    fun engineDisappearsCancelsSubscriptionsAndPolls250msForNextEngine() {
        val e1 = FakeEngine()
        val e2 = FakeEngine()
        e2.controller.vodValue = null
        val h = Harness(initialEngine = e1).start()
        assertEquals(1, e1.controller.activeOf("selection"))

        h.enginePort.current = null
        h.advance(500)
        assertEquals(0, e1.controller.activeOf("selection"))
        assertEquals(0, e1.controller.activeOf("quality"))
        assertEquals(0, e1.controller.activeOf("persistedPlayerCfg"))

        h.advance(249)
        assertEquals(0, e2.controller.activeOf("selection"))
        val nullPeekTime = h.enginePort.peekTimes.last()
        h.enginePort.current = e2
        h.advance(1)
        assertEquals(nullPeekTime + 250L, h.scope.testScheduler.currentTime)
        assertEquals(1, e2.controller.activeOf("selection"))
    }

    @Test
    fun cancellingParentScopeCancelsPollingSubscriptions() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1)
        e1.controller.vodValue = playableInfo(index = 1)
        val running = startInChildScope(h)
        assertEquals(1, e1.controller.activeOf("selection"))

        running.parent.cancel()
        h.scope.runCurrent()
        assertEquals(0, e1.controller.activeOf("selection"))
        assertEquals(0, e1.controller.activeOf("quality"))
        assertEquals(0, e1.controller.activeOf("persistedPlayerCfg"))

        val peeksAtCancel = h.enginePort.peekTimes.size
        val commitsAtCancel = h.host.commitCount
        h.advance(2000)
        e1.controller.vodValue = playableInfo(index = 2)
        e1.controller.selectionFlow.value = Any()
        h.scope.runCurrent()

        assertEquals(peeksAtCancel, h.enginePort.peekTimes.size)
        assertEquals(commitsAtCancel, h.host.commitCount)
        assertTrue(h.history.updates.isEmpty())
    }

    @Test
    fun selectionIgnoresNonMatchingContentOrInvalidLines() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1).start()
        assertEquals(0, h.host.commitCount)

        h.emitSelection(e1, null)
        h.emitSelection(e1, playableInfo(id = "other"))
        h.emitSelection(e1, playableInfo(sourceKey = "B"))
        assertEquals(0, h.host.commitCount)

        val validPlaying = playableInfo(flag = "线路A", index = 1).copy(playerCfg = "cfg")
        h.host.info = null
        h.emitSelection(e1, validPlaying)
        assertEquals(0, h.host.commitCount)
        h.host.info = playableInfo(index = 1)

        h.emitSelection(e1, playableInfo(flag = null, index = 0))
        h.emitSelection(e1, playableInfo(flag = "", index = 0))
        h.emitSelection(e1, playableInfo(flag = "新线路", index = 0))
        val withEmptyLine = playableInfo(lines = mapOf("空线" to emptyList(), "线路A" to listOf("第1集"))).copy(playFlag = "空线")
        h.host.info = withEmptyLine
        h.emitSelection(e1, withEmptyLine)
        assertEquals(0, h.host.commitCount)
        assertTrue(h.history.updates.isEmpty())    }

    @Test
    fun selectionMatchesEpisodeIndexAndFallsBackWithClamp() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1, info = playableInfo(index = 1)).start()

        val playingMatched = playableInfo(flag = "线路A", index = 1, playerCfg = "cfg-from-playing", lines = mapOf("线路A" to listOf("番外", "第3集", "第1集")))
        h.emitSelection(e1, playingMatched)
        assertEquals("线路A", h.host.info?.playFlag)
        assertEquals(2, h.host.info?.playIndex)
        assertEquals("第3集", h.host.info?.playNote)
        assertEquals("cfg-from-playing", h.host.info?.playerCfg)

        val noMatchHighFallback = playableInfo(flag = "线路A", index = 99, lines = mapOf("线路A" to listOf("aaa", "bbb", "ccc")))
        h.emitSelection(e1, noMatchHighFallback)
        assertEquals(2, h.host.info?.playIndex)

        val blankNameLowFallback = playableInfo(flag = "线路A", index = -3, lines = mapOf("线路A" to listOf(" ", "bbb", "ccc")))
        h.emitSelection(e1, blankNameLowFallback)
        assertEquals(0, h.host.info?.playIndex)

        val singleTarget = playableInfo(flag = "单集", index = 9, lines = mapOf("单集" to listOf("唯一")))
        h.host.info = playableInfo(lines = mapOf("单集" to listOf("唯一集名"))).copy(playFlag = "单集", playIndex = 0)
        h.emitSelection(e1, singleTarget)
        assertEquals(0, h.host.info?.playIndex)

        val playingWithoutMap = playableInfo(flag = "线路A", index = 1, playerCfg = "play-map-cfg").copy(seriesMap = null)
        h.host.info = playableInfo(index = 0)
        h.emitSelection(e1, playingWithoutMap)
        assertEquals(1, h.host.info?.playIndex)
        assertEquals("第2集", h.host.info?.playNote)
        assertEquals("play-map-cfg", h.host.info?.playerCfg)
    }

    @Test
    fun selectionUsesPlayingPlayerCfgAndInfoPlayNoteAndDoesNotTouchQualityOrHistory() {
        val e1 = FakeEngine()
        val base = playableInfo(index = 0, playerCfg = "old-cfg").copy(playNote = "旧note")
        val h = Harness(initialEngine = e1, info = base).start()
        h.host.currentQualityOptions = listOf("4K")
        h.host.currentQualitySelected = 1
        h.host.manualLineSwitchPending = true

        val playing = playableInfo(flag = "线路B", index = 2, playerCfg = "play-cfg").copy(
            seriesMap = linkedMapOf("线路B" to mutableListOf(
                VodInfo.VodSeries("甲"), VodInfo.VodSeries("乙"), VodInfo.VodSeries("丙"),
            )),
        )
        h.emitSelection(e1, playing)

        val info = h.host.info!!
        assertEquals("线路B", info.playFlag)
        assertEquals(2, info.playIndex)
        assertEquals("第3集", info.playNote)
        assertEquals("play-cfg", info.playerCfg)
        assertEquals(listOf("4K"), h.host.currentQualityOptions)
        assertEquals(1, h.host.currentQualitySelected)
        assertTrue(h.host.manualLineSwitchPending)
        assertTrue(h.history.updates.isEmpty())
    }

    private fun qualityJson(vararg pairs: String): JSONObject {
        val arr = org.json.JSONArray()
        for (p in pairs) arr.put(p)
        return JSONObject().put("url", arr)
    }

    @Test
    fun qualityParsesOptionsAndOnlyResetsSelectionOnChange() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1).start()
        e1.controller.vodValue = playableInfo(index = 1)
        assertTrue(h.events.none { it.startsWith("qOptions") })

        e1.controller.qualityFlow.value = qualityJson("4K", "u1", "1080P", "u2")
        h.scope.runCurrent()
        assertEquals(listOf("4K", "1080P"), h.host.currentQualityOptions)
        assertEquals(0, h.host.currentQualitySelected)
        val firstQualityEvents = h.events.filter { it.startsWith("q") }
        assertEquals(listOf("qOptions:4K,1080P", "qSelected:0"), firstQualityEvents)

        h.host.currentQualitySelected = 1
        e1.controller.qualityFlow.value = qualityJson("4K", "u1", "1080P", "u2")
        h.scope.runCurrent()
        assertEquals(listOf("4K", "1080P"), h.host.currentQualityOptions)
        assertEquals(1, h.host.currentQualitySelected)
        assertEquals(1, h.events.count { it == "qOptions:4K,1080P" })

        e1.controller.qualityFlow.value = qualityJson("4K", "u1", "蓝光", "u3")
        h.scope.runCurrent()
        assertEquals(listOf("4K", "蓝光"), h.host.currentQualityOptions)
        assertEquals(0, h.host.currentQualitySelected)

        h.host.currentQualitySelected = 1
        e1.controller.qualityFlow.value = JSONObject().put("url", "https://a.com/x.m3u8")
        h.scope.runCurrent()
        assertEquals(listOf(""), h.host.currentQualityOptions)
        assertEquals(0, h.host.currentQualitySelected)

        e1.controller.qualityFlow.value = null
        h.scope.runCurrent()
        assertEquals(emptyList<String>(), h.host.currentQualityOptions)
    }

    @Test
    fun qualityIgnoresNonCurrentContentOrNullVod() {
        val e1 = FakeEngine()
        e1.controller.vodValue = playableInfo(index = 1)
        val h = Harness(initialEngine = e1).start()
        e1.controller.qualityFlow.value = qualityJson("4K", "u1", "1080P", "u2")
        h.scope.runCurrent()
        h.host.currentQualitySelected = 1
        h.events.clear()

        e1.controller.vodValue = playableInfo(id = "other")
        e1.controller.qualityFlow.value = qualityJson("原画", "v1")
        h.scope.runCurrent()

        e1.controller.vodValue = playableInfo(sourceKey = "B")
        e1.controller.qualityFlow.value = qualityJson("原画2", "v2")
        h.scope.runCurrent()

        e1.controller.vodValue = null
        e1.controller.qualityFlow.value = qualityJson("原画3", "v3")
        h.scope.runCurrent()

        e1.controller.vodValue = playableInfo()
        h.host.info = null
        e1.controller.qualityFlow.value = qualityJson("原画4", "v4")
        h.scope.runCurrent()

        assertEquals(listOf("4K", "1080P"), h.host.currentQualityOptions)
        assertEquals(1, h.host.currentQualitySelected)
        assertTrue(h.events.none { it.startsWith("qOptions") || it.startsWith("qSelected") })
    }

    @Test
    fun persistedCfgCommitsAndUpdatesExistingRecordInOrder() {
        val e1 = FakeEngine()
        val info = playableInfo(index = 1, playerCfg = "old-cfg")
        val h = Harness(initialEngine = e1, info = info).start()
        h.host.sourceKey = "CUR"
        h.events.clear()
        e1.controller.vodValue = playableInfo(index = 1)

        e1.controller.persistedFlow.value = "new-cfg"
        h.scope.runCurrent()

        assertEquals("new-cfg", h.host.info?.playerCfg)
        assertEquals(1, h.history.updates.size)
        assertEquals("CUR", h.history.updates.single().first)
        assertEquals("new-cfg", h.history.updates.single().second.playerCfg)
        assertEquals("第2集", h.history.updates.single().second.playNote)
        val commitIdx = h.events.indexOfFirst { it.startsWith("commit:") }
        val updateIdx = h.events.indexOfFirst { it.startsWith("update:") }
        assertTrue(commitIdx >= 0 && updateIdx > commitIdx)
        assertEquals("update:CUR:第2集", h.events[updateIdx])
    }

    @Test
    fun persistedCfgIgnoresNullSameValueAndNonCurrentContent() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1, info = playableInfo(playerCfg = "old-cfg")).start()
        assertTrue(h.history.updates.isEmpty())
        e1.controller.vodValue = playableInfo()

        e1.controller.persistedFlow.value = null
        e1.controller.persistedFlow.value = "old-cfg"
        h.scope.runCurrent()
        assertEquals(0, h.host.commitCount)
        assertTrue(h.history.updates.isEmpty())

        e1.controller.vodValue = playableInfo(id = "other")
        e1.controller.persistedFlow.value = "cfg-a"
        h.scope.runCurrent()

        e1.controller.vodValue = playableInfo(sourceKey = "B")
        e1.controller.persistedFlow.value = "cfg-b"
        h.scope.runCurrent()

        e1.controller.vodValue = playableInfo()
        h.host.info = null
        e1.controller.persistedFlow.value = "cfg-c"
        h.scope.runCurrent()

        assertEquals(0, h.host.commitCount)
        assertTrue(h.history.updates.isEmpty())
    }

    @Test
    fun playbackAndSelectionChangesNeverWriteHistoryRecords() {
        val e1 = FakeEngine()
        e1.controller.vodValue = playableInfo(index = 1)
        val h = Harness(initialEngine = e1).start()

        repeat(5) { index ->
            e1.controller.vodValue = playableInfo(index = index)
            h.emitSelection(e1, playableInfo(index = index))
            e1.controller.qualityFlow.value = qualityJson("原画", "u$index")
            e1.controller.persistedFlow.value = null
            h.advance(1_000)
        }

        assertTrue(h.history.updates.isEmpty())    }

    @Test
    fun musicReturnSkipsOnDifferentIdOrSameSelectionOrNullVod() {
        val e1 = FakeEngine()
        val info = playableInfo(flag = "线路A", index = 1)
        val h = Harness(initialEngine = e1, info = info).start()

        e1.controller.vodValue = playableInfo(id = "other", flag = "线路B", index = 2)
        h.syncMusic()
        e1.controller.vodValue = playableInfo(flag = "线路A", index = 1)
        h.syncMusic()
        e1.controller.vodValue = null
        h.syncMusic()

        assertEquals(0, h.host.commitCount)
        assertTrue(h.host.info === info)
    }

    @Test
    fun musicReturnSyncsOnSameIdDifferentFlagOrIndexAndKeepsInnerSourceKeyCheck() {
        val e1 = FakeEngine()
        val h = Harness(initialEngine = e1, info = playableInfo(flag = "线路A", index = 0)).start()

        e1.controller.vodValue = playableInfo(flag = "线路B", index = 2)
        h.syncMusic()
        assertEquals(1, h.host.commitCount)
        assertEquals("线路B", h.host.info?.playFlag)
        assertEquals(2, h.host.info?.playIndex)
        assertEquals("第3集", h.host.info?.playNote)

        val beforeSameIdOtherSource = h.host.info
        e1.controller.vodValue = playableInfo(sourceKey = "B", flag = "线路A", index = 1)
        h.syncMusic()
        assertEquals(1, h.host.commitCount)
        assertTrue(h.host.info === beforeSameIdOtherSource)
    }

    @Test
    fun prepareSessionReturnsNullWithoutConsumingManualLineSwitch() {
        val h = Harness().start()
        h.host.manualLineSwitchPending = true

        h.host.info = null
        assertNull(h.session())

        h.host.info = playableInfo().copy(playFlag = "缺失线路")
        assertNull(h.session())

        h.host.info = playableInfo().copy(seriesMap = null)
        assertNull(h.session())

        h.host.info = playableInfo().copy(seriesMap = linkedMapOf("线路A" to mutableListOf()))
        assertNull(h.session())

        assertTrue(h.host.manualLineSwitchPending)

        h.host.info = playableInfo(index = 1)
        val first = h.session()
        assertNotNull(first)
        assertTrue(first!!.userPickedLine())
        assertFalse(h.host.manualLineSwitchPending)

        val second = h.session()
        assertNotNull(second)
        assertFalse(second!!.userPickedLine())
    }

    @Test
    fun prepareSessionDeepCopiesFlagsAndSeriesAndKeepsSourceKeyAndPlayNote() {
        val info = playableInfo(index = 1).copy(playNote = "旧playNote")
        val h = Harness(info = info).start()
        h.host.sourceKey = "CUR"

        val session = h.session()!!
        val preview = session.vod()
        assertEquals("第2集", preview.playNote)
        assertEquals("旧playNote", info.playNote)
        assertEquals("CUR", session.sourceKey())
        assertFalse(session.userPickedLine())

        assertNotSame(info, preview)
        assertNotSame(info.seriesFlags, preview.seriesFlags)
        assertNotSame(info.seriesFlags!![0], preview.seriesFlags!![0])
        assertNotSame(info.seriesMap, preview.seriesMap)
        assertNotSame(info.seriesMap!!["线路A"], preview.seriesMap!!["线路A"])
        assertNotSame(info.seriesMap!!["线路A"]!![0], preview.seriesMap!!["线路A"]!![0])

        info.seriesMap!!["线路A"]!!.add(VodInfo.VodSeries("追加集"))
        info.seriesMap!!["线路A"]!!.reverse()
        info.seriesFlags!!.add(VodInfo.VodSeriesFlag("追加线"))
        assertEquals(3, preview.seriesMap!!["线路A"]!!.size)
        assertEquals("第1集", preview.seriesMap!!["线路A"]!![0].name)
        assertEquals(2, preview.seriesFlags!!.size)

        preview.seriesMap!!["线路A"]!!.clear()
        preview.seriesFlags!!.clear()
        assertEquals(4, info.seriesMap!!["线路A"]!!.size)
        assertEquals(3, info.seriesFlags!!.size)

        h.host.info = playableInfo().copy(playIndex = 99, seriesFlags = null)
        val edge = h.session()!!
        assertEquals("", edge.vod().playNote)
        assertNull(edge.vod().seriesFlags)
    }
}
