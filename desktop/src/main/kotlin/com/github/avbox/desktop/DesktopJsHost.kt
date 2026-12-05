package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.catvod.crawler.js.JsHost

import okhttp3.OkHttpClient

class DesktopJsHost(
    private val modules: DesktopModuleSource,
    private val cookies: DesktopCookieStore,
) : JsHost {

    private val reported = HashSet<String>()

    override fun proxyUrl(local: Boolean): String {
        report("proxy")
        return ""
    }

    override fun getCookie(url: String): String = cookies.get(url)

    override fun setCookie(url: String, cookie: String): Boolean = cookies.set(url, cookie)

    override fun client(redirect: Boolean): OkHttpClient? = cookies.client(redirect)

    override fun userAgent(): String = USER_AGENT

    override fun loadModule(name: String): String? = modules.load(name)

    override fun cacheModuleBytecode(name: String, bytecode: ByteArray) {
        modules.cacheBytecode(name, bytecode)
    }

    override fun wantTraditional(): Boolean = false

    private fun report(capability: String) {
        synchronized(reported) {
            if (reported.add(capability)) AppLog.i("js host capability unavailable on desktop: $capability")
        }
    }

    private companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
