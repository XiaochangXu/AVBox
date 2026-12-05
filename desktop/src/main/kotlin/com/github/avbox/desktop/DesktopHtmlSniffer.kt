package com.github.avbox.desktop

import java.net.URI

internal object DesktopHtmlSniffer {

    private val VAR_PATTERNS = listOf(
        Regex("""(?i)hls_?url\s*[:=]\s*["']([^"']{12,})["']"""),
        Regex("""(?i)(?:video|play)_?url\s*[:=]\s*["']([^"']{12,})["']"""),
        Regex("""(?i)"(?:url|playurl|video|source|src|srcurl)"\s*:\s*"([^"]{12,})""""),
    )

    private val MEDIA_PATTERN =
        Regex("""(?i)https?://[^\s"'<>\\]+?\.(?:m3u8|mp4|flv|mkv|mpd|ts)(?:\?[^\s"'<>\\]*)?""")

    private val IMAGE_SUFFIX = Regex("""(?i)\.(jpg|jpeg|png|gif|webp|svg|ico|css|js)(\?|$)""")

    private val MEDIA_SUFFIX = Regex("""(?i)\.(m3u8|mp4|mpd|flv|mkv)(\?|$)""")

    fun find(html: String, pageUrl: String): String? {
        if (html.isEmpty()) return null
        val normalized = html.replace("\\/", "/").replace("\\u002F", "/").replace("\\u002f", "/")
        val pageHost = hostOf(pageUrl)
        val candidates = ArrayList<String>(8)
        VAR_PATTERNS.forEach { pattern ->
            pattern.findAll(normalized).forEach { match ->
                val raw = match.groupValues[1].trim()
                val absolute = absoluteOf(raw, pageUrl) ?: return@forEach
                if (IMAGE_SUFFIX.containsMatchIn(absolute)) return@forEach
                val looksMedia = MEDIA_SUFFIX.containsMatchIn(absolute) || raw.length >= MIN_BARE_LENGTH
                if (looksMedia) candidates.add(absolute)
            }
        }
        MEDIA_PATTERN.findAll(normalized).forEach { match ->
            candidates.add(match.value)
        }
        if (candidates.isEmpty()) return null
        return candidates
            .distinct()
            .sortedWith(compareByDescending<String> { rankOf(it) }
                .thenByDescending { hostOf(it) == pageHost }
                .thenByDescending { it.length })
            .firstOrNull()
    }

    fun absoluteOf(raw: String, pageUrl: String): String? {
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (raw.startsWith("//")) return "https:" + raw
        val resolved = runCatching { URI(pageUrl).resolve(raw).toString() }.getOrNull()
        if (resolved != null && (resolved.startsWith("http://") || resolved.startsWith("https://"))) {
            return resolved
        }
        val origin = runCatching {
            val uri = URI(pageUrl)
            "${uri.scheme}://${uri.authority}"
        }.getOrNull()
        return origin?.plus(raw)
    }

    private fun rankOf(url: String): Int = when {
        url.contains(".m3u8", true) -> 4
        url.contains(".mpd", true) -> 3
        url.contains(".mp4", true) -> 2
        url.contains(".flv", true) || url.contains(".mkv", true) -> 1
        else -> 0
    }

    private fun hostOf(url: String): String = try {
        URI(url).host.orEmpty().lowercase()
    } catch (th: Throwable) {
        ""
    }

    private const val MIN_BARE_LENGTH = 40
}
