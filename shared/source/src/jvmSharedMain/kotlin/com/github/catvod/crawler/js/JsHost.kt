package com.github.catvod.crawler.js

import okhttp3.OkHttpClient

interface JsHost {

    fun proxyUrl(local: Boolean): String

    fun getCookie(url: String): String

    fun setCookie(url: String, cookie: String): Boolean

    fun client(redirect: Boolean): OkHttpClient?

    fun userAgent(): String

    fun loadModule(name: String): String?

    fun cacheModuleBytecode(name: String, bytecode: ByteArray)

    fun wantTraditional(): Boolean
}

object JsHosts {

    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val fallback = object : JsHost {
        override fun proxyUrl(local: Boolean): String = ""

        override fun getCookie(url: String): String = ""

        override fun setCookie(url: String, cookie: String): Boolean = false

        override fun client(redirect: Boolean): OkHttpClient? = null

        override fun userAgent(): String = DEFAULT_USER_AGENT

        override fun loadModule(name: String): String? = null

        override fun cacheModuleBytecode(name: String, bytecode: ByteArray) {
        }

        override fun wantTraditional(): Boolean = false
    }

    @Volatile
    private var installed: JsHost = fallback

    fun install(host: JsHost) {
        installed = host
    }

    fun get(): JsHost = installed
}
