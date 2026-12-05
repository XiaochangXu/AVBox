package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

internal class DesktopSubtitleBridge(private val host: DesktopPlaybackSession) {

    @Volatile
    private var picked = false

    fun resetPicked() {
        picked = false
    }

    fun onFileLoaded(active: DesktopMpvKernel) {
        restore(active)
    }

    fun selectTrack(id: Long, remember: Boolean = true) {
        picked = true
        host.kernel?.selectSubtitleTrack(id)
        if (!remember) return
        val key = memoryKey()
        if (id < 0) {
            DesktopSubtitleMemory.save(key, DesktopSubtitleMemory.offRecord())
        } else if (id > 0) {
            val tracks = tracks()
            val index = tracks.indexOfFirst { it.id == id }
            if (index >= 0) {
                val track = tracks[index]
                DesktopSubtitleMemory.save(
                    key,
                    DesktopSubtitleMemory.trackRecord(track.lang, track.title, index + 1),
                )
            }
        }
    }

    fun cycle() {
        val kernel = host.kernel ?: return
        val tracks = kernel.tracks().filter { it.type == "sub" }
        if (tracks.isEmpty()) return
        val current = tracks.indexOfFirst { it.selected }
        val next = when {
            current < 0 -> tracks.first()
            current + 1 >= tracks.size -> null
            else -> tracks[current + 1]
        }
        selectTrack(next?.id ?: -1, remember = next != null)
        val number = if (next == null) 0 else tracks.indexOfFirst { it.id == next.id } + 1
        host.ui.showTip(next?.let { label(it, number) } ?: "字幕关闭", false)
    }

    fun applyStyle() {
        host.kernel?.applySubtitleStyle()
    }

    fun memoryKey(): String = DesktopSubtitleMemory.contentKey(host.sourceKey, host.vod?.id)

    fun setFile(path: String) {
        picked = true
        val active = host.kernel
        if (active == null) {
            host.postToUi { host.ui.showTip("当前没有正在播放的内容", true) }
            return
        }
        val ok = active.addSubtitleFile(path)
        if (ok) DesktopSubtitleMemory.save(memoryKey(), DesktopSubtitleMemory.fileRecord(path))
        host.postToUi {
            host.ui.showTip(if (ok) "字幕已加载" else "字幕加载失败", !ok)
        }
    }

    fun label(track: DesktopMpvKernel.Track, number: Int): String {
        val codec = track.codec.uppercase(java.util.Locale.ROOT)
        val detailParts = ArrayList<String>(3)
        if (track.title.isNotEmpty()) detailParts.add(track.title)
        when (track.type) {
            "video" -> {
                val resolution = trackResolutionLabel(track.width, track.height)
                if (resolution.isNotEmpty()) detailParts.add(resolution)
                if (codec.isNotEmpty()) detailParts.add(codec)
            }

            "audio" -> {
                if (codec.isNotEmpty()) detailParts.add(codec)
                val channels = trackChannelLabel(track.channels)
                if (channels.isNotEmpty()) detailParts.add(channels)
            }

            else -> if (codec.isNotEmpty()) detailParts.add(codec)
        }
        val detail = if (detailParts.isEmpty()) "#" + track.id else detailParts.joinToString(" / ")
        return trackDisplayName(track.type, number, trackLanguageLabel(track.lang), detail)
    }

    private fun restore(active: DesktopMpvKernel) {
        active.applySubtitleStyle()
        val key = memoryKey()
        if (key.isEmpty()) return
        val record = DesktopSubtitleMemory.load(key) ?: return
        val generation = host.playGeneration
        host.scope.launch {
            repeat(SUBTITLE_RESTORE_ATTEMPTS) {
                delay(SUBTITLE_RESTORE_DELAY_MS)
                if (generation != host.playGeneration || host.kernel !== active || active.isClosed()) return@launch
                if (picked) return@launch
                if (applyRestored(active, record)) return@launch
            }
            AppLog.i("echo-desktop-subtitle-restore pending record=" + record)
        }
    }

    private fun applyRestored(active: DesktopMpvKernel, record: String): Boolean {
        when {
            DesktopSubtitleMemory.isOff(record) -> {
                active.selectSubtitleTrack(-1L)
                AppLog.i("echo-desktop-subtitle-restore off")
            }
            DesktopSubtitleMemory.isFile(record) -> {
                val path = DesktopSubtitleMemory.filePath(record)
                if (path.isEmpty()) return true
                if (File(path).isFile) {
                    active.addSubtitleFile(path)
                    AppLog.i("echo-desktop-subtitle-restore file=" + path)
                }
            }

            DesktopSubtitleMemory.isTrack(record) -> {
                val tracks = active.tracks().filter { it.type == "sub" }
                val ordinal = DesktopSubtitleMemory.trackOrdinal(record)
                if (ordinal > 0) {
                    val track = tracks.getOrNull(ordinal - 1) ?: return false
                    active.selectSubtitleTrack(track.id)
                    AppLog.i("echo-desktop-subtitle-restore ordinal=" + ordinal + " id=" + track.id)
                    return true
                }
                val lang = DesktopSubtitleMemory.trackLang(record)
                val title = DesktopSubtitleMemory.trackTitle(record)
                val track = tracks.firstOrNull { candidate ->
                    (lang.isNotEmpty() && candidate.lang.equals(lang, ignoreCase = true)) ||
                        (title.isNotEmpty() && candidate.title.contains(title, ignoreCase = true))
                }
                if (track == null) return false
                active.selectSubtitleTrack(track.id)
                AppLog.i("echo-desktop-subtitle-restore track=" + track.id + " lang=" + lang)
            }

            else -> return true
        }
        return true
    }

    private fun tracks(): List<DesktopMpvKernel.Track> =
        host.kernel?.tracks()?.filter { it.type == "sub" }.orEmpty()

    private companion object {

        private const val SUBTITLE_RESTORE_DELAY_MS = 600L

        private const val SUBTITLE_RESTORE_ATTEMPTS = 5
    }
}
