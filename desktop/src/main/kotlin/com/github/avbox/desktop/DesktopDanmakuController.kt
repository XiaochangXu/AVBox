package com.github.avbox.desktop

import com.github.avbox.osc.data.settings.DanmuSettingsStore
import com.github.avbox.osc.player.danmu.DanmuParser
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger

internal class DesktopDanmakuController(private val host: DesktopPlaybackSession) {

    private val seq = AtomicInteger()

    @Volatile
    private var job: Job? = null

    @Volatile
    private var lastRaw = ""

    @Volatile
    private var fallbackTried = false

    fun load(raw: String, origin: String) {
        val source = raw.trim()
        if (source.isEmpty()) return
        lastRaw = source
        if (!DanmuSettingsStore.current.open) {
            AppLog.i("echo-danmaku $origin skipped: disabled")
            return
        }
        if (!host.ui.danmuSessionOpen) {
            AppLog.i("echo-danmaku $origin skipped: session closed")
            return
        }
        val current = seq.incrementAndGet()
        val generation = host.playGeneration
        job?.cancel()
        job = host.scope.launch {
            val startedAt = System.currentTimeMillis()
            val text = DesktopDanmakuText.fetch(source)
            val items = DanmuParser.parseXml(text)
            val count = items.size
            if (current != seq.get() || generation != host.playGeneration) return@launch
            AppLog.i(
                "echo-danmaku $origin: source=" + source.take(160)
                    + " length=" + text.length
                    + " count=" + count
                    + " cost=" + (System.currentTimeMillis() - startedAt) + "ms"
            )
            if (count == 0 && text.isNotEmpty()) {
                AppLog.i("echo-danmaku empty-sample: " + text.take(160).replace('\n', ' ').replace('\r', ' '))
            }
            host.postToUi {
                if (current != seq.get() || generation != host.playGeneration) return@postToUi
                host.ui.danmuItems = items
                if (count > 0 && !host.ui.tipLoading) {
                    host.ui.showTip("弹幕已加载（$count 条）", false)
                } else if (count == 0 && origin == "search") {
                    host.ui.showTip("未获取到弹幕内容", true)
                }
            }
            if (count == 0 && origin == "source") searchFallback()
        }
    }

    fun resume() {
        if (host.ui.danmuItems.isNotEmpty()) return
        val raw = lastRaw
        if (raw.isNotEmpty()) {
            load(raw, "resume")
            return
        }
        fallbackTried = false
        searchFallback()
    }

    fun clear() {
        seq.incrementAndGet()
        job?.cancel()
        job = null
        lastRaw = ""
        fallbackTried = false
        DesktopDanmakuText.cancel()
        host.ui.danmuSessionOpen = true
        host.ui.danmuItems = emptyList()
    }

    fun searchFallback() {
        if (fallbackTried) return
        if (!DanmuSettingsStore.current.open || !host.ui.danmuSessionOpen) return
        fallbackTried = true
        val generation = host.playGeneration
        val key = host.sourceKey
        host.scope.launch {
            val url = DesktopDanmakuText.searchOnce(
                name = host.ui.title,
                episode = host.ui.episode,
                source = DesktopConfigStore.current().source(key),
            )
            if (url.isEmpty()) return@launch
            if (generation != host.playGeneration) return@launch
            load(url, "auto")
        }
    }
}
