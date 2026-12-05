package com.github.avbox.desktop

import com.github.avbox.osc.util.LocaleSupport
import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.common_vod
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ResourceLocaleTest {

    @Test
    fun resolvesSimplifiedChinese() {
        assertEquals("点播", textFor("zh-Hans-CN"))
    }

    @Test
    fun normalizesSimplifiedChineseWithoutScript() {
        val raw = Locale.Builder().setLanguage("zh").setRegion("CN").build()
        assertEquals("", raw.script)
        assertEquals("点播", textFor(LocaleSupport.normalizeForResources(raw)))
    }

    @Test
    fun normalizesTraditionalWithoutScript() {
        val raw = Locale.Builder().setLanguage("zh").setRegion("TW").build()
        assertEquals("隨選", textFor(LocaleSupport.normalizeForResources(raw)))
    }

    @Test
    fun resolvesEnglish() {
        assertEquals("VOD", textFor("en-US"))
    }

    @Test
    fun resolvesTraditionalTaiwan() {
        assertEquals("隨選", textFor("zh-Hant-TW"))
    }

    @Test
    fun resolvesTraditionalTaiwanWithoutScript() {
        assertEquals("隨選", textFor("zh-TW"))
    }

    @Test
    fun resolvesTraditionalHongKong() {
        assertEquals("點播", textFor("zh-Hant-HK"))
    }

    @Test
    fun resolvesTraditionalHongKongWithoutScript() {
        assertEquals("點播", textFor("zh-HK"))
    }

    private fun textFor(tag: String): String = textFor(Locale.forLanguageTag(tag))

    private fun textFor(locale: Locale): String {
        val previous = Locale.getDefault()
        Locale.setDefault(locale)
        return try {
            runBlocking { getString(Res.string.common_vod) }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
