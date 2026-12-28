package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.DefaultThemeSeedArgb
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.ThemeMode
import com.github.avbox.osc.util.ThemeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ThemeSettingsStoreTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        ThemeSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsMatchLegacyValues() {
        val snapshot = ThemeSettingsStore.current

        assertEquals(ThemeSource.SYSTEM, snapshot.source)
        assertEquals(ThemeMode.FOLLOW_SYSTEM, snapshot.mode)
        assertEquals(DefaultThemeSeedArgb, snapshot.seedArgb)
        assertEquals("", snapshot.styleName)
        assertEquals("", snapshot.specName)
        assertFalse(snapshot.monet)
        assertEquals(0, store.writes.size)
    }

    @Test
    fun eachSetterWritesOnlyItsOwnKey() {
        ThemeSettingsStore.setSource(ThemeSource.CUSTOM)
        assertEquals(listOf(KVKeys.THEME_SOURCE), store.writes)

        store.writes.clear()
        ThemeSettingsStore.setMode(ThemeMode.DARK)
        assertEquals(listOf(KVKeys.THEME_MODE), store.writes)

        store.writes.clear()
        ThemeSettingsStore.setSeed(0xFF00FF00.toInt())
        assertEquals(listOf(KVKeys.THEME_SEED), store.writes)

        store.writes.clear()
        ThemeSettingsStore.setStyle("Vibrant")
        assertEquals(listOf(KVKeys.THEME_PALETTE_STYLE), store.writes)

        store.writes.clear()
        ThemeSettingsStore.setSpec("SPEC_2021")
        assertEquals(listOf(KVKeys.THEME_SPEC), store.writes)

        store.writes.clear()
        ThemeSettingsStore.setMonet(true)
        assertEquals(listOf(KVKeys.THEME_MONET), store.writes)
    }

    @Test
    fun settersPersistAndPublishSnapshot() {
        ThemeSettingsStore.setSource(ThemeSource.CUSTOM)
        ThemeSettingsStore.setMode(ThemeMode.LIGHT)
        ThemeSettingsStore.setSeed(0xFF123456.toInt())
        ThemeSettingsStore.setStyle("Expressive")
        ThemeSettingsStore.setSpec("SPEC_2021")
        ThemeSettingsStore.setMonet(true)

        assertEquals(ThemeSource.CUSTOM, KV.get(KVKeys.THEME_SOURCE, ThemeSource.SYSTEM))
        assertEquals(ThemeMode.LIGHT, KV.get(KVKeys.THEME_MODE, ThemeMode.FOLLOW_SYSTEM))
        assertEquals(0xFF123456.toInt(), KV.get(KVKeys.THEME_SEED, DefaultThemeSeedArgb))
        assertEquals("Expressive", KV.get(KVKeys.THEME_PALETTE_STYLE, ""))
        assertEquals("SPEC_2021", KV.get(KVKeys.THEME_SPEC, ""))
        assertTrue(KV.get(KVKeys.THEME_MONET, false))

        val snapshot = ThemeSettingsStore.current
        assertEquals(ThemeSource.CUSTOM, snapshot.source)
        assertEquals(ThemeMode.LIGHT, snapshot.mode)
        assertEquals(0xFF123456.toInt(), snapshot.seedArgb)
        assertEquals("Expressive", snapshot.styleName)
        assertEquals("SPEC_2021", snapshot.specName)
        assertTrue(snapshot.monet)
    }

    @Test
    fun isDarkFollowsStoredMode() {
        assertTrue(ThemeSettingsStore.current.isDark(true))
        assertFalse(ThemeSettingsStore.current.isDark(false))

        ThemeSettingsStore.setMode(ThemeMode.LIGHT)
        assertFalse(ThemeSettingsStore.current.isDark(true))

        ThemeSettingsStore.setMode(ThemeMode.DARK)
        assertTrue(ThemeSettingsStore.current.isDark(false))
    }

    @Test
    fun styleNameRoundTripsThroughStorage() {
        KV.put(KVKeys.THEME_PALETTE_STYLE, "FruitSalad")
        ThemeSettingsStore.reloadForTest()

        assertEquals("FruitSalad", ThemeSettingsStore.current.styleName)
    }

}
