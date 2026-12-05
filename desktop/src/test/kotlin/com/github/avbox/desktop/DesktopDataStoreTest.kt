package com.github.avbox.desktop

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.AppDataManager
import com.github.avbox.osc.data.AppGraph
import com.github.avbox.osc.data.CurrentSubscription
import com.github.avbox.osc.util.KV
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

class DesktopDataStoreTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-s1b-data-" + System.nanoTime())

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
    fun historyRoundTrip() = runBlocking {
        val info = VodInfo(id = "vod-1", name = "s1b-history", pic = "https://example.com/a.jpg")
        AppGraph.historyRepository.insertVodRecord("site-a", info)
        val loaded = AppGraph.historyRepository.getVodInfo("site-a", "vod-1")
        assertNotNull(loaded)
        assertEquals("s1b-history", loaded?.name)
        val list = AppGraph.historyRepository.observeVodRecords(CurrentSubscription.cid(), 30).first()
        assertEquals(1, list.size)
        assertEquals("vod-1", list.first().id)
    }

    @Test
    fun collectRoundTrip() = runBlocking {
        AppGraph.collectRepository.insertVodCollect("site-a", VodInfo(id = "vod-2", name = "s1b-collect"))
        val list = AppGraph.collectRepository.observeAll().first()
        assertEquals(1, list.size)
        assertEquals("s1b-collect", list.first().name)
    }

    @Test
    fun followRoundTrip() = runBlocking {
        AppGraph.followRepository.upsert("site-a", VodInfo(id = "vod-3", name = "s1b-follow"), setOf(1, 3), 20)
        val list = AppGraph.followRepository.observeAll().first()
        assertEquals(1, list.size)
        assertEquals("vod-3", list.first().vodId)
        assertEquals(20, list.first().updateHour)
    }
}
