package com.github.avbox.desktop.node

/**
 * 参考 fongmi 的 `node:` 声明式路由：`node:<bundleUrl>#<route>`。
 * route 形如 `/spider/<key>/3`，显式声明后不需要再探测版本形态。
 */
class DesktopNodeRoute(
    val source: String,
    val path: String,
    val query: String = "",
) {

    val key: String
        get() = SITE_ROUTE.find(path)?.groupValues?.getOrNull(1).orEmpty()

    fun pathOf(op: String): String = path.trimEnd('/') + "/" + op.trimStart('/') + query

    companion object {

        private const val PREFIX = "node:"

        private val SITE_ROUTE = Regex("^/spider/([^/]+)/(\\d+)(/[^?]*)?$")

        fun parse(api: String?): DesktopNodeRoute? {
            val text = api?.trim().orEmpty()
            if (!text.startsWith(PREFIX)) return null
            val rest = text.substring(PREFIX.length)
            val hash = rest.indexOf('#')
            if (hash <= 0 || hash == rest.length - 1) return null
            val source = rest.substring(0, hash).trim()
            val raw = rest.substring(hash + 1).trim()
            if (source.isEmpty() || raw.isEmpty()) return null
            val normalized = if (raw.startsWith("/")) raw else "/$raw"
            val cut = normalized.indexOf('?')
            val path = if (cut < 0) normalized else normalized.substring(0, cut)
            val query = if (cut < 0) "" else normalized.substring(cut)
            if (SITE_ROUTE.find(path) == null) return null
            return DesktopNodeRoute(source, path, query)
        }

        fun of(source: String, route: String): String {
            val path = if (route.startsWith("/")) route else "/$route"
            return PREFIX + source + "#" + path
        }
    }
}
