package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceSubtitle
import com.github.avbox.osc.subtitle.SubtitleSourceClient
import com.github.avbox.osc.util.AppLog
import com.github.avbox.shared.core.PlatformEnv
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File
import javax.swing.SwingUtilities

internal class DesktopSubtitleController(
    private val panel: DesktopSubtitlePanelState,
    private val scope: CoroutineScope,
    private val onPicked: (String) -> Unit,
) {

    fun open(title: String) {
        panel.generation++
        panel.open = true
        panel.release = null
        panel.items = emptyList()
        panel.error = ""
        val word = cleanTitle(title)
        panel.word = word
        if (word.isNotEmpty()) search(word)
    }

    fun close() {
        panel.generation++
        panel.open = false
        panel.loading = false
    }

    fun search(raw: String) {
        val word = cleanTitle(raw).ifEmpty { raw.trim() }
        if (word.isEmpty()) {
            panel.error = "请输入影片名"
            return
        }
        panel.generation++
        val generation = panel.generation
        panel.word = word
        panel.loading = true
        panel.error = ""
        panel.release = null
        panel.items = emptyList()
        scope.launch {
            val result = SubtitleSourceClient.search(word, 1)
            onUi {
                if (generation != panel.generation) return@onUi
                panel.loading = false
                if (result == null) {
                    panel.error = "字幕搜索失败"
                } else {
                    panel.items = result.items
                    panel.error = if (result.items.isEmpty()) "未找到字幕" else ""
                }
            }
        }
    }

    fun openRelease(item: SourceSubtitle) {
        panel.generation++
        val generation = panel.generation
        panel.loading = true
        panel.error = ""
        panel.release = item
        panel.items = emptyList()
        scope.launch {
            val result = SubtitleSourceClient.files(item)
            onUi {
                if (generation != panel.generation) return@onUi
                panel.loading = false
                val files = result.getOrNull()
                panel.items = files.orEmpty()
                panel.error = when {
                    result.isFailure -> "获取字幕文件失败"
                    files.isNullOrEmpty() -> "没有可用的字幕文件"
                    else -> ""
                }
            }
        }
    }

    fun pick(item: SourceSubtitle) {
        val generation = panel.generation
        panel.loading = true
        panel.error = ""
        scope.launch {
            val dir = File(PlatformEnv.current().files.filesDir, "subtitles")
            val file = SubtitleSourceClient.download(item, dir, item.name)
            onUi {
                if (generation != panel.generation) return@onUi
                panel.loading = false
                if (file == null) {
                    panel.error = "字幕下载失败"
                } else {
                    AppLog.i("echo-subtitle: saved " + file.absolutePath)
                    panel.open = false
                    onPicked(file.absolutePath)
                }
            }
        }
    }

    fun back() {
        panel.release = null
        panel.error = ""
        panel.items = emptyList()
        if (panel.word.isNotEmpty()) search(panel.word)
    }

    private fun cleanTitle(raw: String): String {
        var word = raw.replace(Regex("(?:（|\\(|\\[|【|\\.mp4|\\.mkv|\\.avi|\\.MP4|\\.MKV|\\.AVI)"), "")
        word = word.replace(Regex("(?:：|\\:|）|\\)|\\]|】|\\.)"), " ")
        return word.take(36).trim()
    }

    private fun onUi(block: () -> Unit) {
        SwingUtilities.invokeLater {
            try {
                block()
            } catch (th: Throwable) {
                AppLog.e("DesktopSubtitle", th)
            }
        }
    }
}
