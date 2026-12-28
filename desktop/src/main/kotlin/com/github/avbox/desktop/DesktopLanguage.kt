package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.LocaleSupport
import java.util.Locale

internal enum class DesktopLanguage(val stored: String, val tag: String?) {
    System("System", null),
    SimplifiedChinese("SimplifiedChinese", "zh-Hans"),
    English("English", "en"),
    TraditionalTW("TraditionalTW", "zh-Hant-TW"),
}

internal object DesktopLanguageManager {

    private const val KEY_LANGUAGE = "app_language"

    fun current(): DesktopLanguage {
        val stored = runCatching { KV.get(KEY_LANGUAGE, DesktopLanguage.System.stored) }
            .getOrDefault(DesktopLanguage.System.stored)
        return DesktopLanguage.entries.firstOrNull { it.stored == stored } ?: DesktopLanguage.System
    }

    fun set(language: DesktopLanguage) {
        KV.put(KEY_LANGUAGE, language.stored)
    }

    fun applyProcessLocale() {
        val tag = current().tag ?: return
        Locale.setDefault(LocaleSupport.normalizeForResources(Locale.forLanguageTag(tag)))
    }
}
