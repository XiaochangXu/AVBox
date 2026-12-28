package com.github.avbox.osc.data

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.EpisodeText
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.VodKeys

object EpisodeTotals {

    private const val KEY = "episode_totals"

    private const val LIMIT = WatchProgressIndex.MAX_TITLES

    fun key(sourceKey: String?, vodId: String?): String = VodKeys.of(sourceKey, vodId)

    fun snapshot(): Map<String, Int> {
        if (UiSettingsStore.current.incognito) return emptyMap()
        return read()
            .mapNotNull { (key, value) -> value.toIntOrNull()?.takeIf { it > 1 }?.let { key to it } }
            .toMap()
    }

    fun episodeCount(episodes: List<String?>): Int? = EpisodeText.episodeCount(episodes)

    fun isNumberedEpisode(name: String?): Boolean = EpisodeText.isNumberedEpisode(name)

    fun put(sourceKey: String?, vodId: String?, total: Int?) {
        if (sourceKey.isNullOrEmpty() || vodId.isNullOrEmpty()) return
        if (UiSettingsStore.current.incognito) return
        putInternal(sourceKey, vodId, total)
    }

    @Synchronized
    fun remove(owner: String) {
        val map = read()
        if (map.remove(owner) == null) return
        KV.put(KEY, map)
    }

    @Synchronized
    fun removeMany(owners: Collection<String>) {
        if (owners.isEmpty()) return
        val map = read()
        var changed = false
        for (owner in owners) {
            if (map.remove(owner) != null) changed = true
        }
        if (!changed) return
        KV.put(KEY, map)
    }

    @Synchronized
    fun retain(owners: Set<String>) {
        val map = read()
        val kept = HashMap<String, String>(map.size)
        for ((id, value) in map) {
            if (owners.contains(id)) kept[id] = value
        }
        if (kept.size == map.size) return
        KV.put(KEY, kept)
    }

    @Synchronized
    fun removeAll() {
        KV.delete(KEY)
    }

    fun putFromVod(vod: VodInfo) {
        val list = vod.playFlag?.let { vod.seriesMap?.get(it) }
        put(vod.sourceKey, vod.id, list?.let { episodeCount(it.map { series -> series.name }) })
    }

    @Synchronized
    private fun putInternal(sourceKey: String, vodId: String, total: Int?) {
        val id = key(sourceKey, vodId)
        val map = read()
        if (total == null || total <= 1) {
            if (map.remove(id) == null) return
        } else {
            val value = total.toString()
            if (map[id] == value) return
            map[id] = value
        }
        if (map.size > LIMIT) map.keys.take(map.size - LIMIT).forEach { map.remove(it) }
        KV.put(KEY, map)
    }

    private fun read(): HashMap<String, String> = KV.get(KEY, HashMap<String, String>())
}
