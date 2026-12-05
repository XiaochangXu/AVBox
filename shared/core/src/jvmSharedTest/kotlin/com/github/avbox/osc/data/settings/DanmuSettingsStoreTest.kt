package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DanmuSettingsStoreTest {

    @Before
    fun setUp() {
        KV.install(InMemoryKeyValueStore())
        DanmuSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsComeFromEmptyStorage() {
        val current = DanmuSettingsStore.current
        assertTrue(current.open)
        assertEquals(6, current.maxLine)
        assertEquals(1.5f, current.speed, 0f)
        assertEquals(1.0f, current.alpha, 0f)
        assertEquals(0.8f, current.sizeScale, 0f)
        assertFalse(current.randomColor)
        assertEquals("", current.api)
        assertFalse(current.useDefaultApi)
    }

    @Test
    fun settersPersistAndPublishSnapshot() {
        DanmuSettingsStore.setOpen(false)
        DanmuSettingsStore.setMaxLine(9)
        DanmuSettingsStore.setSpeed(2.4f)
        DanmuSettingsStore.setAlpha(0.5f)
        DanmuSettingsStore.setSizeScale(1.4f)
        DanmuSettingsStore.setRandomColor(true)
        DanmuSettingsStore.setApi("https://api.example.com")

        assertFalse(KV.get(KVKeys.DANMU_OPEN, true))
        assertEquals(9, KV.get(KVKeys.DANMU_MAX_LINE, 0))
        assertEquals(2.4f, KV.get(KVKeys.DANMU_SPEED, 0f), 0f)
        assertEquals(0.5f, KV.get(KVKeys.DANMU_ALPHA, 0f), 0f)
        assertEquals(1.4f, KV.get(KVKeys.DANMU_SIZE_SCALE, 0f), 0f)
        assertTrue(KV.get(KVKeys.DANMU_RANDOM_COLOR, false))
        assertEquals("https://api.example.com", KV.get(KVKeys.DANMU_API, ""))

        val current = DanmuSettingsStore.current
        assertFalse(current.open)
        assertEquals(9, current.maxLine)
        assertEquals(2.4f, current.speed, 0f)
        assertEquals(0.5f, current.alpha, 0f)
        assertEquals(1.4f, current.sizeScale, 0f)
        assertTrue(current.randomColor)
        assertEquals("https://api.example.com", current.api)
    }

    @Test
    fun numericSettersClampBeforePersisting() {
        DanmuSettingsStore.setMaxLine(0)
        assertEquals(1, KV.get(KVKeys.DANMU_MAX_LINE, 0))
        assertEquals(1, DanmuSettingsStore.current.maxLine)

        DanmuSettingsStore.setMaxLine(99)
        assertEquals(15, KV.get(KVKeys.DANMU_MAX_LINE, 0))
        assertEquals(15, DanmuSettingsStore.current.maxLine)

        DanmuSettingsStore.setAlpha(0f)
        assertEquals(0.1f, KV.get(KVKeys.DANMU_ALPHA, 0f), 0f)
        assertEquals(0.1f, DanmuSettingsStore.current.alpha, 0f)

        DanmuSettingsStore.setAlpha(2f)
        assertEquals(1.0f, KV.get(KVKeys.DANMU_ALPHA, 0f), 0f)
        assertEquals(1.0f, DanmuSettingsStore.current.alpha, 0f)

        DanmuSettingsStore.setSizeScale(0.1f)
        assertEquals(0.6f, KV.get(KVKeys.DANMU_SIZE_SCALE, 0f), 0f)
        assertEquals(0.6f, DanmuSettingsStore.current.sizeScale, 0f)

        DanmuSettingsStore.setSizeScale(3f)
        assertEquals(2.0f, KV.get(KVKeys.DANMU_SIZE_SCALE, 0f), 0f)
        assertEquals(2.0f, DanmuSettingsStore.current.sizeScale, 0f)
    }

    @Test
    fun setApiClearsDefaultMarkerInOneSet() = runBlocking {
        KV.put(KVKeys.DANMU_API_USE_DEFAULT, true)
        DanmuSettingsStore.reloadForTest()
        assertTrue(DanmuSettingsStore.current.useDefaultApi)

        val seen = ArrayList<DanmuSettingsSnapshot>()
        val job = launch(Dispatchers.Unconfined) { DanmuSettingsStore.state.toList(seen) }
        DanmuSettingsStore.setApi("https://api.example.com")
        job.cancel()

        assertEquals(
            listOf("", "https://api.example.com"),
            seen.map { it.api },
        )
        assertEquals("https://api.example.com", KV.get(KVKeys.DANMU_API, ""))
        assertFalse(KV.contains(KVKeys.DANMU_API_USE_DEFAULT))
        assertFalse(DanmuSettingsStore.current.useDefaultApi)
    }

    @Test
    fun otherSettersKeepDefaultMarker() {
        KV.put(KVKeys.DANMU_API_USE_DEFAULT, true)
        DanmuSettingsStore.reloadForTest()

        DanmuSettingsStore.setOpen(false)
        DanmuSettingsStore.setMaxLine(8)
        DanmuSettingsStore.setSpeed(2.4f)
        DanmuSettingsStore.setAlpha(0.5f)
        DanmuSettingsStore.setSizeScale(1.2f)
        DanmuSettingsStore.setRandomColor(true)

        assertTrue(KV.contains(KVKeys.DANMU_API_USE_DEFAULT))
        assertTrue(DanmuSettingsStore.current.useDefaultApi)
    }

    @Test
    fun resetRestoresRenderingDefaultsAndKeepsOpenAndApi() {
        DanmuSettingsStore.setOpen(false)
        DanmuSettingsStore.setApi("https://api.example.com")
        DanmuSettingsStore.setMaxLine(12)
        DanmuSettingsStore.setSpeed(2.4f)
        DanmuSettingsStore.setAlpha(0.4f)
        DanmuSettingsStore.setSizeScale(1.8f)
        DanmuSettingsStore.setRandomColor(true)

        DanmuSettingsStore.reset()

        val current = DanmuSettingsStore.current
        assertEquals(6, current.maxLine)
        assertEquals(1.5f, current.speed, 0f)
        assertEquals(1.0f, current.alpha, 0f)
        assertEquals(0.8f, current.sizeScale, 0f)
        assertFalse(current.randomColor)
        assertFalse(current.open)
        assertEquals("https://api.example.com", current.api)
        assertFalse(KV.contains(KVKeys.DANMU_MAX_LINE))
        assertFalse(KV.contains(KVKeys.DANMU_SPEED))
        assertFalse(KV.contains(KVKeys.DANMU_ALPHA))
        assertFalse(KV.contains(KVKeys.DANMU_SIZE_SCALE))
        assertFalse(KV.contains(KVKeys.DANMU_RANDOM_COLOR))
        assertEquals("https://api.example.com", KV.get(KVKeys.DANMU_API, ""))
    }

}
