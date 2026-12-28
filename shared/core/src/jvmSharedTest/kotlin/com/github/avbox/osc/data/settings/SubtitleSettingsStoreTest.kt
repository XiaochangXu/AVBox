package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class SubtitleSettingsStoreTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        SubtitleSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsLeaveTextSizeUnset() {
        val current = SubtitleSettingsStore.current
        assertEquals(0, current.textStyle)
        assertNull(current.textSize)
        assertEquals(0, current.timeDelay)
        assertEquals(100, current.exoScale)
        assertEquals(0f, current.exoPosition)
    }

    @Test
    fun eachSetterWritesOnlyItsOwnKey() {
        val cases: List<Pair<String, () -> Unit>> = listOf(
            KVKeys.SUBTITLE_TEXT_STYLE to { SubtitleSettingsStore.setTextStyle(1) },
            KVKeys.SUBTITLE_TEXT_SIZE to { SubtitleSettingsStore.setTextSize(28) },
            KVKeys.SUBTITLE_TIME_DELAY to { SubtitleSettingsStore.setTimeDelay(500) },
            KVKeys.SUBTITLE_EXO_SCALE to { SubtitleSettingsStore.setExoScale(120) },
            KVKeys.SUBTITLE_EXO_POSITION to { SubtitleSettingsStore.setExoPosition(1.5f) },
        )
        for ((key, setter) in cases) {
            store.writes.clear()
            setter()
            assertEquals(key, store.writes.single())
        }
    }

    @Test
    fun textSizeOrFallsBackToAutoSizeOnlyWhenUnset() {
        assertEquals(24, SubtitleSettingsStore.current.textSizeOr(24))
        SubtitleSettingsStore.setTextSize(0)
        assertEquals(0, SubtitleSettingsStore.current.textSizeOr(24))
    }

    @Test
    fun settersPersistAndPublishSnapshot() {
        SubtitleSettingsStore.setTextStyle(1)
        SubtitleSettingsStore.setTextSize(28)
        SubtitleSettingsStore.setTimeDelay(-500)
        SubtitleSettingsStore.setExoScale(120)
        SubtitleSettingsStore.setExoPosition(1.5f)

        assertEquals(1, KV.get(KVKeys.SUBTITLE_TEXT_STYLE, 0))
        assertEquals(28, KV.get(KVKeys.SUBTITLE_TEXT_SIZE, 0))
        assertEquals(-500, KV.get(KVKeys.SUBTITLE_TIME_DELAY, 0))
        assertEquals(120, KV.get(KVKeys.SUBTITLE_EXO_SCALE, 0))
        assertEquals(1.5f, KV.get(KVKeys.SUBTITLE_EXO_POSITION, 0f))

        val current = SubtitleSettingsStore.current
        assertEquals(1, current.textStyle)
        assertEquals(28, current.textSize)
        assertEquals(-500, current.timeDelay)
        assertEquals(120, current.exoScale)
        assertEquals(1.5f, current.exoPosition)
    }

    @Test
    fun resetDeletesAllFiveKeysAndRestoresDefaults() {
        SubtitleSettingsStore.setTextStyle(1)
        SubtitleSettingsStore.setTextSize(28)
        SubtitleSettingsStore.setTimeDelay(1000)
        SubtitleSettingsStore.setExoScale(120)
        SubtitleSettingsStore.setExoPosition(2.0f)
        store.removals.clear()

        SubtitleSettingsStore.reset()

        assertEquals(
            listOf(
                KVKeys.SUBTITLE_TEXT_SIZE,
                KVKeys.SUBTITLE_TIME_DELAY,
                KVKeys.SUBTITLE_TEXT_STYLE,
                KVKeys.SUBTITLE_EXO_SCALE,
                KVKeys.SUBTITLE_EXO_POSITION,
            ),
            store.removals,
        )
        val current = SubtitleSettingsStore.current
        assertEquals(SubtitleSettingsSnapshot(), current)
        assertNull(current.textSize)
    }

    @Test
    fun textSizeRoundTripsThroughStorage() {
        SubtitleSettingsStore.setTextSize(0)
        SubtitleSettingsStore.reloadForTest()
        assertEquals(0, SubtitleSettingsStore.current.textSize)

        SubtitleSettingsStore.reset()
        SubtitleSettingsStore.reloadForTest()
        assertNull(SubtitleSettingsStore.current.textSize)
    }

}
