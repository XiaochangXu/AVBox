package com.github.avbox.desktop

import org.json.JSONObject

data class DesktopWebCookie(val url: String, val keys: List<String>)

data class DesktopWebRequest(
    val url: String,
    val mode: String? = null,
    val cookies: List<DesktopWebCookie> = emptyList(),
)

fun readNodeWeb(json: JSONObject?): DesktopWebRequest? {
    val web = json?.optJSONObject("web") ?: return null
    val url = web.optString("url")
    if (url.isEmpty()) return null
    return DesktopWebRequest(url, web.optString("mode").takeIf { it.isNotEmpty() }, readWebCookies(web, url))
}

fun readWebCookies(source: JSONObject, fallbackUrl: String): List<DesktopWebCookie> {
    val array = source.optJSONArray("cookie") ?: return emptyList()
    val groups = ArrayList<DesktopWebCookie>()
    for (index in 0 until array.length()) {
        val item = array.optJSONObject(index) ?: continue
        val keys = item.optJSONArray("keys") ?: continue
        val names = ArrayList<String>()
        for (position in 0 until keys.length()) {
            keys.optString(position).takeIf { it.isNotEmpty() }?.let { names.add(it) }
        }
        if (names.isEmpty()) continue
        groups.add(DesktopWebCookie(item.optString("url").ifEmpty { fallbackUrl }, names))
    }
    return groups
}
