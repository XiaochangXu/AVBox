package com.github.avbox.osc.util

import com.google.gson.Gson
import com.google.gson.JsonObject
import okhttp3.Interceptor
import okhttp3.Request
import java.net.URLDecoder

object VodPicHeaders {

    private const val TAG = "VodPicHeaders"

    @JvmField
    val interceptor: Interceptor = Interceptor { chain ->
        val request = chain.request()
        val parsed = parse(request.url.toString())
        if (parsed == null) {
            chain.proceed(request)
        } else {
            chain.proceed(rewrite(request, parsed.first, parsed.second))
        }
    }

    @JvmStatic
    fun parse(raw: String): Pair<String, Map<String, String>>? {
        if (raw.startsWith("data:") || !raw.contains('@')) return null
        val url = raw.split("@")[0]
        if (url.isEmpty()) return null
        val headers = LinkedHashMap<String, String>()
        grab(raw, "@Headers")?.let { json ->
            try {
                val decoded = URLDecoder.decode(json, "UTF-8")
                val obj = Gson().fromJson(decoded, JsonObject::class.java)
                for (key in obj.keySet()) put(headers, key, obj.get(key)?.asString)
            } catch (th: Throwable) {
                AppLog.d(TAG, "pic url @Headers decode failed, skip extra headers")
            }
        }
        put(headers, "Cookie", grab(raw, "@Cookie"))
        put(headers, "User-Agent", grab(raw, "@User-Agent"))
        put(headers, "Referer", grab(raw, "@Referer"))
        return url to headers
    }

    @JvmStatic
    fun rewrite(request: Request, url: String, headers: Map<String, String>): Request {
        val builder = request.newBuilder().url(url)
        for ((key, value) in headers) builder.header(key, value)
        return builder.build()
    }

    private fun grab(raw: String, key: String): String? =
        if (raw.contains("$key=")) raw.split("$key=")[1].split("@")[0] else null

    private fun put(target: MutableMap<String, String>, key: String, value: String?) {
        if (key.isEmpty() || value.isNullOrEmpty()) return
        target[key] = value
    }
}
