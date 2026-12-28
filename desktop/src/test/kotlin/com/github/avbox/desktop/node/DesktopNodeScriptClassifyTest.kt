package com.github.avbox.desktop.node

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopNodeScriptClassifyTest {

    @Test
    fun catvodModuleIsNamed() {
        val head = "  var bootLogPath = 'cat-boot.log'; globalThis.__catpawExportKeys = []"
        assertTrue(DesktopNodeProcess.classify(head).contains("CatVod"))
    }

    @Test
    fun websiteBundleIsNamed() {
        val head = "globalThis.websiteBundle = function() { return `"
        assertTrue(DesktopNodeProcess.classify(head).contains("网页资源包"))
    }

    @Test
    fun drpyRuleIsNamed() {
        assertTrue(DesktopNodeProcess.classify("var rule = {\n  title: 'x'\n}").contains("drpy"))
    }

    @Test
    fun plainScriptFallsBackToUnknown() {
        assertEquals(DesktopNodeProcess.UNKNOWN_SCRIPT, DesktopNodeProcess.classify("console.log(1)"))
    }
}
