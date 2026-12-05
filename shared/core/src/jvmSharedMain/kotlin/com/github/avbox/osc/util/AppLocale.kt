package com.github.avbox.osc.util

import java.util.Locale

object AppLocale {

    @Volatile
    private var provider: (() -> Locale)? = null

    fun install(source: () -> Locale) {
        provider = source
    }

    fun current(): Locale = provider?.invoke() ?: Locale.getDefault()
}
