package com.github.avbox.desktop

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopMpvRenderOptionsTest {

    private val saved = HashMap<String, String?>()

    @After
    fun tearDown() {
        for ((key, value) in saved) {
            if (value == null) System.clearProperty(key) else System.setProperty(key, value)
        }
        saved.clear()
    }

    @Test
    fun directOutputUsesGpuNextWithColorHint() {
        resetProperties()
        val options = DesktopMpvKernel.renderOptions(WID, true, false, BUFFER)
        assertEquals("gpu-next", options.value("vo"))
        assertEquals("d3d11", options.value("gpu-context"))
        assertEquals("auto", options.value("target-colorspace-hint"))
        assertEquals(WID.toString(), options.value("wid"))
        assertEquals("auto-safe", options.value("hwdec"))
        assertNull(options.value("gpu-api"))
        assertNull(options.value("ao"))
    }

    @Test
    fun voPropertyRollsBackToLegacyGpu() {
        resetProperties()
        System.setProperty("avbox.desktop.vo", "gpu")
        val options = DesktopMpvKernel.renderOptions(WID, true, false, BUFFER)
        assertEquals("gpu", options.value("vo"))
        assertEquals("d3d11", options.value("gpu-context"))
        assertNull(options.value("target-colorspace-hint"))
    }

    @Test
    fun blankVoPropertyFallsBackToGpuNext() {
        resetProperties()
        System.setProperty("avbox.desktop.vo", "  ")
        assertEquals("gpu-next", DesktopMpvKernel.renderOptions(WID, true, false, BUFFER).value("vo"))
    }

    @Test
    fun embeddedOutputKeepsLibmpvWithoutWindowOptions() {
        resetProperties()
        val options = DesktopMpvKernel.renderOptions(null, false, false, BUFFER)
        assertEquals("libmpv", options.value("vo"))
        assertNull(options.value("wid"))
        assertNull(options.value("gpu-context"))
        assertNull(options.value("target-colorspace-hint"))
        assertEquals("no", options.value("hwdec"))
    }

    @Test
    fun audioOnlyKeepsNullAudioOutput() {
        resetProperties()
        assertEquals("null", DesktopMpvKernel.renderOptions(WID, true, true, BUFFER).value("ao"))
    }

    @Test
    fun extraOptionsLandLastSoTheyOverrideDefaults() {
        resetProperties()
        System.setProperty("avbox.desktop.mpvOptions", "target-trc=gamma2.2; vo = gpu ;tone-mapping=bt.2390")
        val options = DesktopMpvKernel.renderOptions(WID, true, false, BUFFER)
        assertEquals("gpu", options.value("vo"))
        assertEquals("gamma2.2", options.value("target-trc"))
        assertEquals("bt.2390", options.value("tone-mapping"))
        assertTrue(options.indexOfLast { it.first == "vo" } > options.indexOfFirst { it.first == "gpu-context" })
        assertEquals("tone-mapping", options.last().first)
    }

    @Test
    fun extraOptionsSkipEntriesWithoutKeyOrSeparator() {
        resetProperties()
        System.setProperty("avbox.desktop.mpvOptions", "novalue;=x;vo=gpu;")
        val options = DesktopMpvKernel.renderOptions(WID, true, false, BUFFER)
        assertEquals("gpu", options.value("vo"))
        assertNull(options.value("novalue"))
        assertEquals(listOf("vo=gpu"), DesktopMpvKernel.extraOptions().map { it.first + "=" + it.second })
    }

    @Test
    fun emptyExtraOptionsAddNothing() {
        resetProperties()
        System.setProperty("avbox.desktop.mpvOptions", "  ;  ")
        val options = DesktopMpvKernel.renderOptions(WID, true, false, BUFFER)
        assertEquals(0, DesktopMpvKernel.extraOptions().size)
        assertEquals("gpu-next", options.value("vo"))
    }

    @Test
    fun bufferBytesArePassedThrough() {
        resetProperties()
        assertEquals(BUFFER, DesktopMpvKernel.renderOptions(WID, true, false, BUFFER).value("demuxer-max-bytes"))
    }

    private fun resetProperties() {
        for (key in listOf("avbox.desktop.vo", "avbox.desktop.mpvOptions")) {
            if (!saved.containsKey(key)) saved[key] = System.getProperty(key)
            System.clearProperty(key)
        }
    }

    private fun List<Pair<String, String>>.value(name: String): String? =
        lastOrNull { it.first == name }?.second

    private companion object {

        private const val WID = 0x1A2BL

        private const val BUFFER = "1073741824"
    }
}
