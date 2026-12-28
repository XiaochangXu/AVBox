package com.github.avbox.desktop

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.shared.core.PlatformEnv

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient

import org.json.JSONArray
import org.json.JSONObject

import java.io.File

class DesktopCookieStore : CookieJar {

    private class Entry(val origin: String, val cookie: Cookie)

    private val lock = Any()

    private val entries = ArrayList<Entry>()

    private val file: File by lazy {
        File(PlatformEnv.current().files.filesDir, "cookies.json")
    }

    @Volatile
    private var redirectClient: OkHttpClient? = null

    @Volatile
    private var noRedirectClient: OkHttpClient? = null

    init {
        load()
    }

    fun get(url: String): String {
        val httpUrl = url.toHttpUrlOrNull() ?: return ""
        val matched = synchronized(lock) { entries.map { it.cookie }.filter { it.matches(httpUrl) } }
        return matched.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun values(url: String): Map<String, String> {
        val httpUrl = url.toHttpUrlOrNull() ?: return emptyMap()
        return synchronized(lock) {
            entries.map { it.cookie }.filter { it.matches(httpUrl) }.associate { it.name to it.value }
        }
    }

    fun setRaw(url: String, setCookie: String): Boolean {
        val httpUrl = url.toHttpUrlOrNull() ?: return false
        val cookie = Cookie.parse(httpUrl, ensurePath(setCookie.trim())) ?: return false
        synchronized(lock) {
            entries.removeAll { same(it.cookie, cookie) }
            entries.add(Entry(url, cookie))
        }
        persist()
        return true
    }

    fun set(url: String, cookie: String): Boolean {
        val httpUrl = url.toHttpUrlOrNull() ?: return false
        val parsed = parseCookies(httpUrl, cookie)
        if (parsed.isEmpty()) return false
        synchronized(lock) {
            for (item in parsed) {
                entries.removeAll { same(it.cookie, item) }
                entries.add(Entry(url, item))
            }
        }
        persist()
        return true
    }

    fun client(redirect: Boolean): OkHttpClient? {
        val cached = if (redirect) redirectClient else noRedirectClient
        if (cached != null) return cached
        val base = if (redirect) HttpClients.defaultClient else HttpClients.noRedirectClient
        if (base == null) return null
        val built = base.newBuilder().cookieJar(this).build()
        if (redirect) redirectClient = built else noRedirectClient = built
        return built
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        synchronized(lock) {
            for (cookie in cookies) {
                entries.removeAll { same(it.cookie, cookie) }
                entries.add(Entry(url.toString(), cookie))
            }
        }
        persist()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = synchronized(lock) {
        entries.map { it.cookie }.filter { it.matches(url) }
    }

    private fun same(left: Cookie, right: Cookie): Boolean =
        left.name == right.name && left.domain == right.domain && left.path == right.path

    private fun parseCookies(url: HttpUrl, raw: String): List<Cookie> {
        val text = raw.trim()
        if (text.isEmpty()) return emptyList()
        Cookie.parse(url, ensurePath(text))?.let { return listOf(it) }
        return text.split(';')
            .map { it.trim() }
            .filter { it.contains('=') }
            .mapNotNull { Cookie.parse(url, ensurePath(it)) }
    }

    private fun ensurePath(cookie: String): String =
        if (cookie.contains("path=", ignoreCase = true)) cookie else "$cookie; path=/"

    private fun load() {
        val source = file
        if (!source.isFile) return
        try {
            val array = JSONArray(source.readText())
            synchronized(lock) {
                entries.clear()
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val origin = item.optString("origin")
                    val raw = item.optString("cookie")
                    val httpUrl = origin.toHttpUrlOrNull() ?: continue
                    val cookie = Cookie.parse(httpUrl, raw) ?: continue
                    entries.add(Entry(origin, cookie))
                }
            }
        } catch (th: Throwable) {
            AppLog.e("DesktopCookieStore", "load cookies failed", th)
        }
    }

    private fun persist() {
        val array = JSONArray()
        synchronized(lock) {
            for (entry in entries) {
                array.put(JSONObject().put("origin", entry.origin).put("cookie", entry.cookie.toString()))
            }
        }
        try {
            file.parentFile?.mkdirs()
            file.writeText(array.toString())
        } catch (th: Throwable) {
            AppLog.e("DesktopCookieStore", "persist cookies failed", th)
        }
    }
}
