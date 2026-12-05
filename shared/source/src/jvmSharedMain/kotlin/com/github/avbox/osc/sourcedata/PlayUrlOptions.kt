package com.github.avbox.osc.sourcedata

import org.json.JSONArray
import org.json.JSONObject

data class PlayUrlOption(val name: String, val url: String)

object PlayUrlOptions {

    fun parse(raw: Any?): List<PlayUrlOption> = when (raw) {
        null -> emptyList()
        is JSONArray -> pairs(raw)
        is JSONObject -> values(raw)
        else -> text(raw.toString())
    }

    fun first(raw: Any?): String = parse(raw).firstOrNull { it.url.isNotEmpty() }?.url.orEmpty()

    fun names(raw: Any?): List<String> = parse(raw).map { it.name }

    private fun text(raw: String): List<PlayUrlOption> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (trimmed.startsWith("[")) {
            val array = runCatching { JSONArray(trimmed) }.getOrNull()
            if (array != null) return pairs(array)
        }
        return listOf(PlayUrlOption("", trimmed))
    }

    private fun pairs(array: JSONArray): List<PlayUrlOption> {
        if (array.length() == 0) return emptyList()
        if (array.length() == 1) return listOf(PlayUrlOption("", array.optString(0)))
        val options = ArrayList<PlayUrlOption>(array.length() / 2)
        var index = 0
        while (index + 1 < array.length()) {
            options.add(PlayUrlOption(array.optString(index), array.optString(index + 1)))
            index += 2
        }
        return options
    }

    private fun values(raw: JSONObject): List<PlayUrlOption> {
        val values = raw.optJSONArray("values")
        if (values != null) {
            val options = ArrayList<PlayUrlOption>(values.length())
            for (index in 0 until values.length()) {
                val item = values.optJSONObject(index) ?: continue
                options.add(PlayUrlOption(item.optString("n"), item.optString("v")))
            }
            return options
        }
        val url = raw.optString("url")
        return if (url.isEmpty()) emptyList() else listOf(PlayUrlOption("", url))
    }
}
