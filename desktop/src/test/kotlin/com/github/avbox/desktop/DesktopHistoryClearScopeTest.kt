package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppDataManager
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.data.EpisodeTotals
import com.github.avbox.osc.data.PlaybackProgress
import com.github.avbox.osc.data.WatchProgressIndex
import com.github.avbox.osc.data.WatchProgressStore
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.MD5
import com.github.avbox.osc.util.VodKeys
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopHistoryClearScopeTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-history-clear-" + System.nanoTime())

    private val cidA = "https://sub-a.example/config.json"

    private val cidB = "https://sub-b.example/config.json"

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        val dir = File(PlatformEnv.current().files.filesDir, "databases")
        dir.mkdirs()
        AppDataManager.init(dir)
    }

    @After
    fun tearDown() {
        AppDataManager.close()
        root.deleteRecursively()
    }

    @Test
    fun clearHistoryInBKeepsSubscriptionAData() = runBlocking {
        val vodA = VodInfo(id = "a-1", name = "A片", sourceKey = "site-a")
        val vodB = VodInfo(id = "b-1", name = "B片", sourceKey = "site-b")
        seedHistory(cidA, "site-a", vodA)
        seedHistory(cidB, "site-b", vodB)

        val ownerA = WatchProgressStore.ownerOf("site-a", "a-1")!!
        val ownerB = WatchProgressStore.ownerOf("site-b", "b-1")!!
        val progressKeyA = "site-a" + "a-1" + "flagA" + 0 + "第1集"
        val progressKeyB = "site-b" + "b-1" + "flagB" + 0 + "第1集"
        val positionA = 32 * 60 * 1000L
        val duration = 60 * 60 * 1000L
        assertTrue(WatchProgressStore.save(ownerA, progressKeyA, positionA, duration))
        assertTrue(WatchProgressStore.save(ownerB, progressKeyB, 40 * 60 * 1000L, duration))
        WatchProgressStore.submitAndAwait { }
        assertTrue(PlaybackProgress.flush(vodA, positionA.toInt(), duration.toInt()))
        assertTrue(PlaybackProgress.flush(vodB, (40 * 60 * 1000), duration.toInt()))
        EpisodeTotals.put("site-a", "a-1", 12)
        EpisodeTotals.put("site-b", "b-1", 24)
        DesktopTrackMemory.save("site-a@a-1", DesktopTrackMemory.AUDIO, "A/国语/aac/2")
        DesktopTrackMemory.save("site-b@b-1", DesktopTrackMemory.AUDIO, "A/英语/aac/2")
        DesktopSubtitleMemory.save("site-a@a-1", DesktopSubtitleMemory.offRecord())
        DesktopSubtitleMemory.save("site-b@b-1", DesktopSubtitleMemory.offRecord())
        DesktopContentPrefs.setSpeed(DesktopContentPrefs.key("site-a", "a-1"), 1.5f)
        DesktopContentPrefs.setSpeed(DesktopContentPrefs.key("site-b", "b-1"), 2.0f)
        DesktopSkipMarks.setEnd(WatchProgressStore.ownerOf("site-a", "a-1"), 60)
        DesktopSkipMarks.setEnd(WatchProgressStore.ownerOf("site-b", "b-1"), 30)
        assertTrue(WatchProgressStore.canRecord(progressKeyA))

        KV.put(KVKeys.API_URL, cidB)
        val library = DesktopLibraryController(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        library.clearHistory()
        awaitHistoryCleared(ownerB, progressKeyB)

        assertTrue(AppGraph.historyRepository.getVodRecordRefs(cidB).isEmpty())
        assertEquals("a-1", AppGraph.historyRepository.getVodRecordRefs(cidA).single().vodId)

        assertNull(readProgress(progressKeyB))
        assertEquals("", KV.get(WatchProgressIndex.keyOf(ownerB), ""))
        assertEquals(positionA, readProgress(progressKeyA))
        assertTrue(KV.get(WatchProgressIndex.keyOf(ownerA), "").isNotEmpty())
        assertTrue(WatchProgressStore.canRecord(progressKeyA))
        assertFalse(WatchProgressStore.canRecord(progressKeyB))

        assertNull(PlaybackProgress.percents.value[VodKeys.of("site-b", "b-1")])
        assertEquals(positionA.toInt() * 100 / duration.toInt(), PlaybackProgress.percents.value[VodKeys.of("site-a", "a-1")])
        assertNull(EpisodeTotals.snapshot()[VodKeys.of("site-b", "b-1")])
        assertEquals(12, EpisodeTotals.snapshot()[VodKeys.of("site-a", "a-1")])

        assertNull(DesktopTrackMemory.load("site-b@b-1", DesktopTrackMemory.AUDIO))
        assertEquals("A/国语/aac/2", DesktopTrackMemory.load("site-a@a-1", DesktopTrackMemory.AUDIO))
        assertNull(DesktopSubtitleMemory.load("site-b@b-1"))
        assertEquals(DesktopSubtitleMemory.offRecord(), DesktopSubtitleMemory.load("site-a@a-1"))
        assertNull(DesktopContentPrefs.speed(DesktopContentPrefs.key("site-b", "b-1")))
        assertEquals(1.5f, DesktopContentPrefs.speed(DesktopContentPrefs.key("site-a", "a-1")))
        assertEquals(0, DesktopSkipMarks.endSeconds(WatchProgressStore.ownerOf("site-b", "b-1")))
        assertEquals(60, DesktopSkipMarks.endSeconds(WatchProgressStore.ownerOf("site-a", "a-1")))
        assertEquals(cidB, CurrentSubscription.cid())
    }

    @Test
    fun deleteHistoryItemsKeepsOtherItemsAndSubscriptionData() = runBlocking {
        val vodA = VodInfo(id = "a-2", name = "A片2", sourceKey = "site-a")
        val vodB1 = VodInfo(id = "b-2", name = "B片2", sourceKey = "site-b")
        val vodB2 = VodInfo(id = "b-3", name = "B片3", sourceKey = "site-b")
        seedHistory(cidA, "site-a", vodA)
        seedHistory(cidB, "site-b", vodB1)
        seedHistory(cidB, "site-b", vodB2)
        val keyA = "site-aa-2flagA0第1集"
        val keyB1 = "site-bb-2flagB0第1集"
        val keyB2 = "site-bb-3flagB0第1集"
        val ownerA = WatchProgressStore.ownerOf("site-a", "a-2")!!
        val ownerB1 = WatchProgressStore.ownerOf("site-b", "b-2")!!
        val ownerB2 = WatchProgressStore.ownerOf("site-b", "b-3")!!
        assertTrue(WatchProgressStore.save(ownerA, keyA, 32 * 60 * 1000L, 60 * 60 * 1000L))
        assertTrue(WatchProgressStore.save(ownerB1, keyB1, 32 * 60 * 1000L, 60 * 60 * 1000L))
        assertTrue(WatchProgressStore.save(ownerB2, keyB2, 32 * 60 * 1000L, 60 * 60 * 1000L))
        WatchProgressStore.submitAndAwait { }
        DesktopTrackMemory.save("site-b@b-2", DesktopTrackMemory.AUDIO, "A/国语/aac/2")
        DesktopTrackMemory.save("site-b@b-3", DesktopTrackMemory.AUDIO, "A/英语/aac/2")
        DesktopTrackMemory.save("site-a@a-2", DesktopTrackMemory.AUDIO, "A/日语/aac/2")

        KV.put(KVKeys.API_URL, cidB)
        val library = DesktopLibraryController(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined))
        library.deleteHistoryItems(listOf(vodB1))
        awaitCondition {
            AppGraph.historyRepository.getVodRecordRefs(cidB).none { it.vodId == "b-2" } &&
                KV.get(WatchProgressIndex.keyOf(ownerB1), "").isEmpty()
        }

        assertEquals(listOf("b-3"), AppGraph.historyRepository.getVodRecordRefs(cidB).map { it.vodId })
        assertEquals(listOf("a-2"), AppGraph.historyRepository.getVodRecordRefs(cidA).map { it.vodId })
        assertNull(readProgress(keyB1))
        assertEquals(32 * 60 * 1000L, readProgress(keyB2))
        assertEquals(32 * 60 * 1000L, readProgress(keyA))
        assertNull(DesktopTrackMemory.load("site-b@b-2", DesktopTrackMemory.AUDIO))
        assertEquals("A/英语/aac/2", DesktopTrackMemory.load("site-b@b-3", DesktopTrackMemory.AUDIO))
        assertEquals("A/日语/aac/2", DesktopTrackMemory.load("site-a@a-2", DesktopTrackMemory.AUDIO))
    }

    private suspend fun seedHistory(cid: String, sourceKey: String, vod: VodInfo) {
        KV.put(KVKeys.API_URL, cid)
        AppGraph.historyRepository.insertVodRecord(sourceKey, vod)
    }

    private suspend fun readProgress(progressKey: String): Long? {
        WatchProgressStore.submitAndAwait { }
        val key = MD5.string2MD5(progressKey)
        return WatchProgressStore.submitAndAwait {
            AppGraph.cacheRepository.get(key) as? Long
        }
    }

    private suspend fun awaitHistoryCleared(ownerB: String, progressKeyB: String) {
        withTimeout(10_000) {
            while (
                AppGraph.historyRepository.getVodRecordRefs(cidB).isNotEmpty() ||
                KV.contains(WatchProgressIndex.keyOf(ownerB)) ||
                DesktopContentPrefs.speed(DesktopContentPrefs.key("site-b", "b-1")) != null
            ) {
                delay(20)
            }
        }
        WatchProgressStore.submitAndAwait { }
        assertNull(readProgress(progressKeyB))
    }

    private suspend fun awaitCondition(check: suspend () -> Boolean) {
        withTimeout(10_000) {
            while (!check()) delay(20)
        }
        WatchProgressStore.submitAndAwait { }
    }
}
