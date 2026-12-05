package com.github.avbox.osc.util

object EpisodeText {

    private val INDEX_PATTERNS = listOf(
        Regex("^第?\\s*(\\d{1,4})\\s*[集期话話]?\\s*(?:\\.[a-z0-9]{1,5})?$"), // i18n: keep(R13:集数正则)
        Regex("^(?:ep|e|episode)\\.?\\s*(\\d{1,4})\\s*(?:\\.[a-z0-9]{1,5})?$", RegexOption.IGNORE_CASE),
    )

    private fun episodeIndexOf(name: String?): Int? {
        val text = name?.trim().orEmpty()
        if (text.isEmpty()) return null
        INDEX_PATTERNS.forEach { pattern ->
            val match = pattern.find(text) ?: return@forEach
            val value = match.groupValues.drop(1).firstOrNull { it.isNotEmpty() }?.toIntOrNull()
            if (value != null) return value
        }
        return null
    }

    fun episodeCount(episodes: List<String?>): Int? {
        val indexes = episodes.mapNotNull { episodeIndexOf(it) }.toSet()
        return if (indexes.size >= 2) indexes.size else null
    }

    fun isNumberedEpisode(name: String?): Boolean = episodeIndexOf(name) != null
}
