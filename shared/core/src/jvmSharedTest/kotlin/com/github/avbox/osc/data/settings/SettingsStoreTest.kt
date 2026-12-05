package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class SettingsStoreTest {

    private lateinit var storage: InMemoryKeyValueStore

    @Before
    fun setUp() {
        storage = InMemoryKeyValueStore()
        KV.install(storage)
    }

    @Test
    fun persistRunsBeforeSnapshotPublish() {
        val slot = SettingsSlot(0)
        var observedDuringPersist = -1
        slot.set(persist = { observedDuringPersist = slot.current }, transform = { it + 1 })
        assertEquals(0, observedDuringPersist)
        assertEquals(1, slot.current)
    }

    @Test
    fun setPersistsAndEmitsNewSnapshot() = runBlocking {
        val store = SampleSettingsStore()
        val seen = ArrayList<SampleSettings>()
        val job = launch(Dispatchers.Unconfined) { store.state.toList(seen) }
        store.setMaxLine(9)
        job.cancel()
        assertEquals(listOf(6, 9), seen.map { it.maxLine })
        assertEquals(9, KV.get(KVKeys.DANMU_MAX_LINE, 0))
    }

    @Test
    fun reloadPicksUpExternalWrite() {
        val store = SampleSettingsStore()
        KV.put(KVKeys.DANMU_MAX_LINE, 12)
        assertEquals(6, store.current.maxLine)
        store.reload()
        assertEquals(12, store.current.maxLine)
    }

    @Test
    fun clampedValueIsPersistedAndPublished() {
        val store = SampleSettingsStore()
        store.setMaxLine(99)
        assertEquals(15, store.current.maxLine)
        assertEquals(15, KV.get(KVKeys.DANMU_MAX_LINE, 0))
        store.setMaxLine(0)
        assertEquals(1, store.current.maxLine)
        assertEquals(1, KV.get(KVKeys.DANMU_MAX_LINE, 0))
    }

    @Test
    fun pairedWriteClearsDefaultMarkerInOneSet() = runBlocking {
        KV.put(KVKeys.DANMU_API_USE_DEFAULT, true)
        val store = SampleSettingsStore()
        val seen = ArrayList<SampleSettings>()
        val job = launch(Dispatchers.Unconfined) { store.state.toList(seen) }
        store.setApi("https://api.example.com")
        job.cancel()
        assertEquals(listOf("", "https://api.example.com"), seen.map { it.api })
        assertEquals("https://api.example.com", KV.get(KVKeys.DANMU_API, ""))
        assertFalse(KV.contains(KVKeys.DANMU_API_USE_DEFAULT))
    }

    @Test
    fun sameValueStillWritesButDoesNotReemit() = runBlocking {
        val store = SampleSettingsStore()
        val seen = ArrayList<SampleSettings>()
        val job = launch(Dispatchers.Unconfined) { store.state.toList(seen) }
        store.setMaxLine(6)
        store.setMaxLine(6)
        job.cancel()
        assertEquals(listOf(6), seen.map { it.maxLine })
        assertEquals(2, storage.writes.count { it == KVKeys.DANMU_MAX_LINE })
    }
}

private data class SampleSettings(
    val maxLine: Int = 6,
    val api: String = "",
)

private class SampleSettingsStore {

    private val slot = SettingsSlot(load())

    val state = slot.state

    val current: SampleSettings
        get() = slot.current

    fun setMaxLine(value: Int) =
        slot.set(
            persist = { KV.put(KVKeys.DANMU_MAX_LINE, it.maxLine) },
            transform = { it.copy(maxLine = value.coerceIn(1, 15)) },
        )

    fun setApi(value: String) =
        slot.set(
            persist = {
                KV.put(KVKeys.DANMU_API, it.api)
                KV.delete(KVKeys.DANMU_API_USE_DEFAULT)
            },
            transform = { it.copy(api = value) },
        )

    fun reload() = slot.reload { load() }

    private fun load(): SampleSettings = SampleSettings(
        maxLine = KV.get(KVKeys.DANMU_MAX_LINE, 6).coerceIn(1, 15),
        api = KV.get(KVKeys.DANMU_API, ""),
    )
}
