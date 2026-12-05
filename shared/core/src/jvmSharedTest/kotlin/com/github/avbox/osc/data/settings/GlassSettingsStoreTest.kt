package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.LiquidGlassSpec
import com.github.avbox.osc.util.liquidGlassDefaultEnabled
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GlassSettingsStoreTest {

    private lateinit var store: InMemoryKeyValueStore

    @Before
    fun setUp() {
        store = InMemoryKeyValueStore()
        KV.install(store)
        GlassSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsMatchPlatformAndDesignValues() {
        val snapshot = GlassSettingsStore.current

        assertEquals(liquidGlassDefaultEnabled, snapshot.navbarEnabled)
        assertEquals(liquidGlassDefaultEnabled, snapshot.controlsEnabled)
        assertEquals(LiquidGlassSpec.DEFAULT_BLUR_DP, snapshot.blurDp, 0f)
        assertEquals(LiquidGlassSpec.DEFAULT_DISTORTION_DP, snapshot.distortionDp, 0f)
        assertEquals(LiquidGlassSpec.DEFAULT_TRANSLUCENCY, snapshot.translucency, 0f)
        assertEquals(LiquidGlassSpec.DEFAULT_DISPERSION, snapshot.dispersion)
        assertEquals(0, store.writes.size)
    }

    @Test
    fun eachSetterWritesOnlyItsOwnKey() {
        GlassSettingsStore.setNavbarEnabled(true)
        assertEquals(listOf(KVKeys.LIQUID_GLASS_NAVBAR), store.writes)

        store.writes.clear()
        GlassSettingsStore.setControlsEnabled(false)
        assertEquals(listOf(KVKeys.LIQUID_GLASS_CONTROLS), store.writes)

        store.writes.clear()
        GlassSettingsStore.setBlurDp(20f)
        assertEquals(listOf(KVKeys.LIQUID_GLASS_BLUR), store.writes)

        store.writes.clear()
        GlassSettingsStore.setDistortionDp(10f)
        assertEquals(listOf(KVKeys.LIQUID_GLASS_DISTORTION), store.writes)

        store.writes.clear()
        GlassSettingsStore.setTranslucency(0.25f)
        assertEquals(listOf(KVKeys.LIQUID_GLASS_TRANSLUCENCY), store.writes)

        store.writes.clear()
        GlassSettingsStore.setDispersion(false)
        assertEquals(listOf(KVKeys.LIQUID_GLASS_DISPERSION), store.writes)
    }

    @Test
    fun numericSettersClampBeforePersisting() {
        GlassSettingsStore.setBlurDp(100f)
        assertEquals(LiquidGlassSpec.BLUR_RANGE.endInclusive, KV.get(KVKeys.LIQUID_GLASS_BLUR, -1f), 0f)
        assertEquals(LiquidGlassSpec.BLUR_RANGE.endInclusive, GlassSettingsStore.current.blurDp, 0f)

        GlassSettingsStore.setBlurDp(-5f)
        assertEquals(LiquidGlassSpec.BLUR_RANGE.start, GlassSettingsStore.current.blurDp, 0f)

        GlassSettingsStore.setDistortionDp(99f)
        assertEquals(LiquidGlassSpec.DISTORTION_RANGE.endInclusive, GlassSettingsStore.current.distortionDp, 0f)

        GlassSettingsStore.setTranslucency(-1f)
        assertEquals(LiquidGlassSpec.TRANSLUCENCY_RANGE.start, GlassSettingsStore.current.translucency, 0f)
        assertEquals(LiquidGlassSpec.TRANSLUCENCY_RANGE.start, KV.get(KVKeys.LIQUID_GLASS_TRANSLUCENCY, -1f), 0f)
    }

    @Test
    fun restoreDefaultsOnlyTouchesFourRenderingKeys() {
        GlassSettingsStore.setNavbarEnabled(true)
        GlassSettingsStore.setControlsEnabled(true)
        GlassSettingsStore.setBlurDp(20f)
        GlassSettingsStore.setDistortionDp(10f)
        GlassSettingsStore.setTranslucency(0.25f)
        GlassSettingsStore.setDispersion(false)
        store.writes.clear()

        GlassSettingsStore.restoreDefaults()

        assertEquals(
            listOf(
                KVKeys.LIQUID_GLASS_BLUR,
                KVKeys.LIQUID_GLASS_DISTORTION,
                KVKeys.LIQUID_GLASS_TRANSLUCENCY,
                KVKeys.LIQUID_GLASS_DISPERSION,
            ),
            store.writes,
        )
        val snapshot = GlassSettingsStore.current
        assertEquals(LiquidGlassSpec.DEFAULT_BLUR_DP, snapshot.blurDp, 0f)
        assertEquals(LiquidGlassSpec.DEFAULT_DISTORTION_DP, snapshot.distortionDp, 0f)
        assertEquals(LiquidGlassSpec.DEFAULT_TRANSLUCENCY, snapshot.translucency, 0f)
        assertEquals(LiquidGlassSpec.DEFAULT_DISPERSION, snapshot.dispersion)
        assertTrue(snapshot.navbarEnabled)
        assertTrue(snapshot.controlsEnabled)
    }

    @Test
    fun storedValuesAreClampedOnLoad() {
        KV.put(KVKeys.LIQUID_GLASS_BLUR, 999f)
        KV.put(KVKeys.LIQUID_GLASS_TRANSLUCENCY, -3f)
        GlassSettingsStore.reloadForTest()

        assertEquals(LiquidGlassSpec.BLUR_RANGE.endInclusive, GlassSettingsStore.current.blurDp, 0f)
        assertEquals(LiquidGlassSpec.TRANSLUCENCY_RANGE.start, GlassSettingsStore.current.translucency, 0f)
    }

}
