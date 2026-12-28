package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppDataManager
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.EpisodeTotals
import com.github.avbox.osc.data.HistoryWriter
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.VodKeys
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopHistoryWriterTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-history-writer-" + System.nanoTime())

    private val cid = "https://sub-history.example/config.json"

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        UiSettingsStore.setIncognito(false)
        KV.put(KVKeys.API_URL, cid)
        val dir = File(PlatformEnv.current().files.filesDir, "databases")
        dir.mkdirs()
        AppDataManager.init(dir)
        UiSettingsStore.setIncognito(false)
    }

    @After
    fun tearDown() {
        UiSettingsStore.setIncognito(false)
        AppDataManager.close()
        root.deleteRecursively()
    }

    private fun vod(id: String, name: String = "片名-$id", playIndex: Int = 0): VodInfo = VodInfo(
        id = id,
        name = name,
        sourceKey = "site-a",
        playFlag = "线路A",
        playIndex = playIndex,
        seriesMap = linkedMapOf(
            "线路A" to mutableListOf(
                VodInfo.VodSeries("第1集"),
                VodInfo.VodSeries("第2集"),
                VodInfo.VodSeries("第3集"),
            ),
        ),
    )

    @Test
    fun updateVodRecordData_onlyUpdatesExistingDataWithoutBumpingOrderOrCount() = runBlocking {
        val repo = AppGraph.historyRepository
        val withCfgA = vod("a-1").copy(playerCfg = "cfg-old")
        val withCfgB = vod("b-1", playIndex = 1).copy(playerCfg = "cfg-b")
        repo.insertVodRecord("site-a", withCfgA)
        Thread.sleep(5)
        repo.insertVodRecord("site-a", withCfgB)

        val dao = AppDataManager.get().getVodRecordDao()
        val beforeA = dao.getVodRecord(cid, "site-a", "a-1")!!
        val orderBefore = repo.getVodRecordRefs(cid).map { it.vodId }
        assertEquals(listOf("b-1", "a-1"), orderBefore)

        assertTrue(repo.updateVodRecordData("site-a", withCfgA.copy(playIndex = 2, playerCfg = "cfg-new")))

        val afterA = dao.getVodRecord(cid, "site-a", "a-1")!!
        assertEquals(beforeA.id, afterA.id)
        assertEquals(beforeA.updateTime, afterA.updateTime)
        assertEquals(orderBefore, repo.getVodRecordRefs(cid).map { it.vodId })
        val loaded = repo.getVodInfo("site-a", "a-1")
        assertNotNull(loaded)
        assertEquals("cfg-new", loaded?.playerCfg)
        assertEquals(2, loaded?.playIndex)
        assertEquals("第3集", loaded?.playNote)
    }

    @Test
    fun repositoryWrites_respectIncognitoAndNeverCreateOnUpdate() = runBlocking {
        val repo = AppGraph.historyRepository
        assertFalse(repo.updateVodRecordData("site-a", vod("missing")))
        assertTrue(repo.getVodRecordRefs(cid).isEmpty())

        repo.insertVodRecord("site-a", vod("a-1").copy(playerCfg = "cfg-1"))
        UiSettingsStore.setIncognito(true)
        repo.insertVodRecord("site-a", vod("incog-new"))
        assertFalse(repo.updateVodRecordData("site-a", vod("a-1").copy(playerCfg = "cfg-2")))
        assertFalse(repo.touchVodRecord("site-a", "a-1"))
        UiSettingsStore.setIncognito(false)

        assertEquals("cfg-1", repo.getVodInfo("site-a", "a-1")?.playerCfg)
        assertEquals(listOf("a-1"), repo.getVodRecordRefs(cid).map { it.vodId })
    }

    @Test
    fun historyWriter_asyncWriteAndUpdateData_shareSingleQueueAndSyncEpisodeTotals() = runBlocking {
        val repo = AppGraph.historyRepository
        val first = vod("h-1", playIndex = 1).copy(sourceKey = "other-field-src")
        HistoryWriter.write("site-a", first)
        awaitCondition {
            repo.getVodInfo("site-a", "h-1") != null &&
                EpisodeTotals.snapshot()[VodKeys.of("site-a", "h-1")] == 3
        }

        val saved = repo.getVodInfo("site-a", "h-1")
        assertEquals("site-a", saved?.sourceKey)
        assertEquals("第2集", saved?.playNote)
        assertEquals(3, EpisodeTotals.snapshot()[VodKeys.of("site-a", "h-1")])

        val dao = AppDataManager.get().getVodRecordDao()
        val beforeTime = dao.getVodRecord(cid, "site-a", "h-1")!!.updateTime

        HistoryWriter.updateData("site-a", first.copy(playerCfg = "cfg-late", playIndex = 2))
        HistoryWriter.updateData("site-a", vod("never-created"))
        HistoryWriter.write("site-a", vod("sentinel"))
        awaitCondition { repo.getVodInfo("site-a", "sentinel") != null }

        assertEquals("cfg-late", repo.getVodInfo("site-a", "h-1")?.playerCfg)
        assertEquals(beforeTime, dao.getVodRecord(cid, "site-a", "h-1")?.updateTime)
        assertNull(repo.getVodInfo("site-a", "never-created"))
        assertEquals(setOf("h-1", "sentinel"), repo.getVodRecordRefs(cid).map { it.vodId }.toSet())
    }

    private suspend fun awaitCondition(block: suspend () -> Boolean) {
        withTimeout(10_000) {
            while (!block()) delay(20)
        }
    }
}
