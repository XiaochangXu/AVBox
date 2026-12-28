package com.github.catvod.crawler.js

import android.webkit.WebSettings

import com.github.avbox.osc.io.FileUtils
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.LanguageManager
import com.github.avbox.osc.util.UserAgentPool
import com.github.catvod.Proxy

import okhttp3.OkHttpClient

object AppJsHost : JsHost {

    override fun proxyUrl(local: Boolean): String = Proxy.getUrl(local)

    override fun getCookie(url: String): String = WebViewCookies.getCookie(url)

    override fun setCookie(url: String, cookie: String): Boolean = WebViewCookies.setCookie(url, cookie)

    override fun client(redirect: Boolean): OkHttpClient = WebViewCookies.client(redirect)

    override fun userAgent(): String {
        return try {
            WebSettings.getDefaultUserAgent(requireNotNull(AppContextHolder.context()) { "app context not initialized" })
        } catch (th: Throwable) {
            AppLog.e("AppJsHost", th)
            UserAgentPool.random()
        }
    }

    override fun loadModule(name: String): String? = FileUtils.loadModule(name)

    override fun cacheModuleBytecode(name: String, bytecode: ByteArray) {
        FileUtils.setCacheByte(name, bytecode)
    }

    override fun wantTraditional(): Boolean = LanguageManager.isTraditional()
}
