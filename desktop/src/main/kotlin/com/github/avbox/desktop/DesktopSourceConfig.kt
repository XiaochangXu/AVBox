package com.github.avbox.desktop

import com.github.avbox.desktop.node.DesktopNodeRoute
import com.github.avbox.osc.util.MD5
import org.json.JSONArray
import org.json.JSONObject

internal object DesktopSourceConfig {

    private const val SPIDER_TYPE = 3

    private const val TIMEOUT_SECONDS = 60

    private val GENERIC_NAMES = setOf("index", "main", "spider", "app", "server")

    private val SITE_ROUTE = Regex("^/spider/([^/]+)/(\\d+)(/[^?]*)?(\\?.*)?$")

    fun singleSite(origin: String, name: String): String? {
        val url = origin.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        if (DesktopSourceSupport.spiderKind(url) == DesktopSpiderKind.None) return null
        val site = JSONObject()
            .put("key", keyOf(url))
            .put("name", displayName(url, name))
            .put("type", SPIDER_TYPE)
            .put("api", url)
            .put("searchable", 1)
            .put("quickSearch", 1)
            .put("timeout", TIMEOUT_SECONDS)
        return JSONObject().put("sites", JSONArray().put(site)).toString()
    }

    fun clientJsSite(api: String, name: String): String {
        val site = JSONObject()
            .put("key", keyOfClientJs(api))
            .put("name", displayName(api, name))
            .put("type", SPIDER_TYPE)
            .put("api", api)
            .put("searchable", 1)
            .put("quickSearch", 1)
            .put("timeout", TIMEOUT_SECONDS)
        return JSONObject().put("sites", JSONArray().put(site)).toString()
    }

    fun keyOfClientJs(api: String): String {
        val path = api.substringBefore('?').trimEnd('/', '\\')
        val file = path.substringAfterLast('/').substringAfterLast('\\')
        val base = file.removeSuffix(".md5").substringBeforeLast('.').keepKeyChars()
        val parent = path.substringBeforeLast('/', "").substringBeforeLast('\\').substringAfterLast('/').substringAfterLast('\\').keepKeyChars()
        return when {
            base.isNotEmpty() && base.lowercase() !in GENERIC_NAMES -> base
            parent.isNotEmpty() -> parent
            else -> "js_" + (MD5.encode(api).orEmpty().take(8))
        }
    }

    private fun String.keepKeyChars(): String = filter { it.isLetterOrDigit() || it == '_' || it == '-' }

    fun sitesFromCatalog(api: String, catalog: String): String? {
        val root = runCatching { JSONObject(catalog) }.getOrNull() ?: return null
        val payload = root.optJSONObject("data") ?: root
        val video = payload.optJSONObject("video") ?: payload
        val array = video.optJSONArray("sites") ?: return null
        val sites = JSONArray()
        val seen = HashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            if (!isEnabled(item.opt("enable"))) continue
            val route = routeOf(item) ?: continue
            if (!seen.add(route.substringBefore('?'))) continue
            val siteKey = siteKeyOf(item, route)
            if (siteKey.isEmpty()) continue
            val site = JSONObject(item.toString())
            site.put("key", siteKey)
            site.put("name", textOf(item, "name").ifEmpty { siteKey })
            site.put("type", SPIDER_TYPE)
            site.put("api", DesktopNodeRoute.of(api, route))
            if (site.optInt("timeout", 0) <= 0) site.put("timeout", TIMEOUT_SECONDS)
            sites.put(site)
        }
        if (sites.length() == 0) return null
        video.put("sites", sites)
        video.remove("danmuSearchUrl")
        return video.toString()
    }

    /** 只认 `/spider/<key>/<type>` 形态：源声明的类型不参与过滤，与 fongmi `NodeConfigMapper` 一致。 */
    private fun routeOf(item: JSONObject): String? {
        val raw = textOf(item, "api")
        val rawRoute = if (raw.isNotEmpty()) routePathOf(raw) else {
            val key = textOf(item, "key").removePrefix("nodejs_")
            if (key.isEmpty()) return null
            "/spider/" + key + "/" + item.optInt("type", SPIDER_TYPE)
        }
        return SITE_ROUTE.find(rawRoute)?.value
    }

    private fun siteKeyOf(item: JSONObject, route: String): String =
        textOf(item, "key").removePrefix("nodejs_")
            .ifEmpty { SITE_ROUTE.find(route)?.groupValues?.getOrNull(1).orEmpty() }

    /** 源端 JSON 里 null / 对象 / 数组字段很常见，只接受标量，其余取空串再兜底。 */
    private fun textOf(item: JSONObject, name: String): String = when (val value = item.opt(name)) {
        null, JSONObject.NULL -> ""
        is String -> value.trim()
        is Number, is Boolean -> value.toString()
        else -> ""
    }

    private fun routePathOf(api: String): String {
        val scheme = api.indexOf("://")
        if (scheme < 0) return if (api.startsWith("/")) api else "/$api"
        val rest = api.substring(scheme + 3)
        val slash = rest.indexOf('/')
        return if (slash < 0) "/" else rest.substring(slash)
    }

    private fun isEnabled(value: Any?): Boolean = when (value) {
        null, JSONObject.NULL -> true
        is Boolean -> value
        is Number -> value.toInt() != 0
        else -> {
            val text = value.toString().trim()
            !text.equals("false", ignoreCase = true) && text != "0"
        }
    }

    fun keyOf(url: String): String {
        val digest = MD5.encode(url).orEmpty()
        val prefix = if (DesktopSourceSupport.spiderKind(url) == DesktopSpiderKind.Py) "py_" else "node_"
        return prefix + digest.take(8)
    }

    fun displayName(url: String, name: String): String {
        val given = name.trim()
        if (given.isNotEmpty()) return given
        val path = url.substringBefore('?').trimEnd('/', '\\')
        val file = path.substringAfterLast('/').substringAfterLast('\\')
        val base = file.removeSuffix(".md5").substringBeforeLast('.').trim()
        val parent = path.substringBeforeLast('/', "").substringBeforeLast('\\').substringAfterLast('/').substringAfterLast('\\').trim()
        return when {
            base.isNotEmpty() && base.lowercase() !in GENERIC_NAMES -> base
            parent.isNotEmpty() -> parent
            else -> keyOf(url)
        }
    }
}
