package com.github.avbox.osc.util

import java.util.Locale

object LocaleSupport {

    fun normalizeForResources(locale: Locale): Locale {
        if (!locale.language.equals("zh", ignoreCase = true)) return locale
        if (locale.script.isNotEmpty()) return locale
        val script = if (isTraditionalCountry(locale.country)) "Hant" else "Hans"
        return Locale.Builder()
            .setLocale(locale)
            .setScript(script)
            .build()
    }

    private fun isTraditionalCountry(country: String): Boolean =
        country.equals("TW", ignoreCase = true) ||
            country.equals("HK", ignoreCase = true) ||
            country.equals("MO", ignoreCase = true)
}
