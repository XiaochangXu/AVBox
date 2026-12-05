package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import java.net.CookieHandler
import java.net.URI

internal object DesktopCookies {

    private const val COOKIE = "Cookie"

    private const val SET_COOKIE = "Set-Cookie"

    private const val SET_COOKIE2 = "Set-Cookie2"

    val store: DesktopCookieStore by lazy { DesktopCookieStore() }

    @Volatile
    private var installed: Boolean = false

    fun install() {
        if (installed) return
        installed = true
        runCatching { CookieHandler.setDefault(DesktopWebCookieHandler(store)) }
            .onFailure { AppLog.e("DesktopCookies", "cookie handler install failed", it) }
    }

    private class DesktopWebCookieHandler(private val store: DesktopCookieStore) : CookieHandler() {

        override fun get(uri: URI, requestHeaders: Map<String, List<String>>): Map<String, List<String>> {
            val raw = store.get(uri.toString())
            if (raw.isEmpty()) return emptyMap()
            return mapOf(COOKIE to listOf(raw))
        }

        override fun put(uri: URI, responseHeaders: Map<String, List<String>>) {
            for ((name, values) in responseHeaders) {
                if (!name.equals(SET_COOKIE, true) && !name.equals(SET_COOKIE2, true)) continue
                for (value in values) store.setRaw(uri.toString(), value)
            }
        }
    }
}
