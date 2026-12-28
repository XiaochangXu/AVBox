package com.github.avbox.desktop

import java.net.URI

internal object DesktopMediaProbe {

    fun needsSniffGuard(url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        if (url.contains("/proxy?")) return false
        if (isLoopback(url)) return false
        return !com.github.avbox.osc.util.ConfigDefaults.isVideoFormat(url)
    }

    private fun isLoopback(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull() ?: return false
        return host == "127.0.0.1" || host.equals("localhost", ignoreCase = true) ||
            host == "::1" || host == "[::1]"
    }

    fun needsHlsProbe(url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        if (path.endsWith(".m3u8") || path.endsWith(".mpd")) return false
        if (KNOWN_MEDIA_SUFFIXES.any { path.endsWith(it) }) return false
        if (url.contains("m3u8", ignoreCase = true)) return true
        val lastSegment = path.substringAfterLast('/')
        return !lastSegment.contains('.')
    }

    private val KNOWN_MEDIA_SUFFIXES = listOf(
        ".mp4", ".m4v", ".mkv", ".flv", ".ts", ".mov", ".webm", ".avi",
        ".mp3", ".m4a", ".aac", ".wav", ".flac", ".ogg",
    )
}
