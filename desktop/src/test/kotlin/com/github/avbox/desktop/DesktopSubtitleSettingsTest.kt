package com.github.avbox.desktop

import com.github.avbox.osc.data.settings.SubtitleSettingsStore
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class DesktopSubtitleSettingsTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-desktop-subtitle-" + System.nanoTime())

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopSubtitleSettings.reset()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun delayAndStyleGoThroughStoreSnapshot() {
        DesktopSubtitleSettings.setDelayMs(750)
        DesktopSubtitleSettings.setStyle(DesktopSubtitleSettings.STYLE_PINK)

        assertEquals(750, KV.get(KVKeys.SUBTITLE_TIME_DELAY, 0))
        assertEquals(DesktopSubtitleSettings.STYLE_PINK, KV.get(KVKeys.SUBTITLE_TEXT_STYLE, 0))
        assertEquals(750, SubtitleSettingsStore.current.timeDelay)
        assertEquals(DesktopSubtitleSettings.STYLE_PINK, SubtitleSettingsStore.current.textStyle)
        assertEquals(750, DesktopSubtitleSettings.delayMs())
        assertEquals(DesktopSubtitleSettings.STYLE_PINK, DesktopSubtitleSettings.style())
    }

    @Test
    fun resetRestoresSharedDefaultsWithoutTouchingOtherSubtitleKeys() {
        KV.put(KVKeys.SUBTITLE_TEXT_SIZE, 42)
        KV.put(KVKeys.SUBTITLE_EXO_SCALE, 130)
        KV.put(KVKeys.SUBTITLE_EXO_POSITION, 0.5f)
        DesktopSubtitleSettings.setSize(80)
        DesktopSubtitleSettings.setPos(60)
        DesktopSubtitleSettings.setDelayMs(1000)
        DesktopSubtitleSettings.setStyle(DesktopSubtitleSettings.STYLE_PINK)

        DesktopSubtitleSettings.reset()

        assertEquals(DesktopSubtitleSettings.SIZE_DEFAULT, DesktopSubtitleSettings.size())
        assertEquals(DesktopSubtitleSettings.POS_DEFAULT, DesktopSubtitleSettings.pos())
        assertEquals(0, DesktopSubtitleSettings.delayMs())
        assertEquals(DesktopSubtitleSettings.STYLE_DEFAULT, DesktopSubtitleSettings.style())
        assertEquals(0, SubtitleSettingsStore.current.timeDelay)
        assertEquals(DesktopSubtitleSettings.STYLE_DEFAULT, SubtitleSettingsStore.current.textStyle)
        assertEquals(42, KV.get(KVKeys.SUBTITLE_TEXT_SIZE, 0))
        assertEquals(130, KV.get(KVKeys.SUBTITLE_EXO_SCALE, 0))
        assertEquals(0.5f, KV.get(KVKeys.SUBTITLE_EXO_POSITION, 0f), 0.0001f)
        assertFalse(KV.contains(KVKeys.DESKTOP_SUBTITLE_SIZE))
        assertFalse(KV.contains(KVKeys.DESKTOP_SUBTITLE_POS))
    }

    @Test
    fun sizeAndPosStayClampedAndLocal() {
        DesktopSubtitleSettings.setSize(500)
        DesktopSubtitleSettings.setPos(-10)

        assertEquals(DesktopSubtitleSettings.SIZE_MAX, DesktopSubtitleSettings.size())
        assertEquals(DesktopSubtitleSettings.POS_MIN, DesktopSubtitleSettings.pos())
        assertEquals(DesktopSubtitleSettings.SIZE_MAX, KV.get(KVKeys.DESKTOP_SUBTITLE_SIZE, 0))
        assertEquals(DesktopSubtitleSettings.POS_MIN, KV.get(KVKeys.DESKTOP_SUBTITLE_POS, 0))
    }
}
