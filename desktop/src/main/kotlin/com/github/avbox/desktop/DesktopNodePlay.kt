package com.github.avbox.desktop

import java.util.concurrent.atomic.AtomicReference

/**
 * 最近一次 `/play` 的 flag/id 快照，语义对齐 fongmi 的 `NodeClient.setPlayInfo`：
 * node 源在播放中通过桥接 `getPlayInfo` 反查当前剧集，弹幕自动匹配依赖它。
 */
internal object DesktopNodePlay {

    private class Entry(val flag: String, val id: String)

    private val entry = AtomicReference<Entry?>(null)

    fun record(flag: String?, id: String?) {
        val value = id.orEmpty().trim()
        if (value.isEmpty()) return
        entry.set(Entry(flag.orEmpty().trim(), value))
    }

    fun current(): Pair<String, String>? = entry.get()?.let { it.flag to it.id }

    fun clear() {
        entry.set(null)
    }
}
