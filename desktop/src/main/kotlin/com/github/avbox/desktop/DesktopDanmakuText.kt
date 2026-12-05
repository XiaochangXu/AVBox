package com.github.avbox.desktop

import com.github.avbox.osc.player.danmu.DanmakuApi
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.player.danmu.DanmuSourceText
import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object DesktopDanmakuText {

    suspend fun fetch(input: String?): String = withContext(Dispatchers.IO) {
        DanmuSourceText.fetch(input)
    }

    suspend fun searchOnce(name: String, episode: String, source: SourceBean?): String {
        if (!DanmakuApi.canSearch(source)) return ""
        val url = runCatching { DanmakuApi.search(name, episode) }.getOrNull().orEmpty().trim()
        AppLog.i(
            "echo-danmaku auto search: name=" + name.take(48)
                + " episode=" + episode.take(32)
                + " url=" + url.take(120)
        )
        return url
    }

    fun cancel() {
        DanmuSourceText.cancel()
    }
}
