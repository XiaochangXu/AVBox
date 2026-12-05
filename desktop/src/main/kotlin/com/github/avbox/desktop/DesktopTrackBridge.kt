package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class DesktopTrackBridge(private val host: DesktopPlaybackSession) {

    @Volatile
    private var audioPicked = false

    @Volatile
    private var videoPicked = false

    fun resetPicked() {
        audioPicked = false
        videoPicked = false
    }

    fun onFileLoaded(active: DesktopMpvKernel) {
        restore(active)
    }

    fun selectAudio(id: Long) {
        audioPicked = true
        host.kernel?.selectAudioTrack(id)
        if (id <= 0) return
        val key = memoryKey()
        if (key.isEmpty()) return
        val track = audioTracks().firstOrNull { it.id == id } ?: return
        DesktopTrackMemory.save(key, DesktopTrackMemory.AUDIO, audioFingerprint(track))
    }

    fun selectVideo(id: Long) {
        videoPicked = true
        host.kernel?.selectVideoTrack(id)
        if (id <= 0) return
        val key = memoryKey()
        if (key.isEmpty()) return
        val track = videoTracks().firstOrNull { it.id == id } ?: return
        DesktopTrackMemory.save(key, DesktopTrackMemory.VIDEO, videoFingerprint(track))
    }

    private fun memoryKey(): String = DesktopTrackMemory.contentKey(host.sourceKey, host.vod?.id)

    private fun audioFingerprint(track: DesktopMpvKernel.Track): String =
        DesktopTrackMemory.audioFingerprint(trackLanguageLabel(track.lang), track.codec, track.channels)

    private fun videoFingerprint(track: DesktopMpvKernel.Track): String =
        DesktopTrackMemory.videoFingerprint(track.codec, track.width, track.height)

    private fun audioTracks(): List<DesktopMpvKernel.Track> =
        host.kernel?.tracks()?.filter { it.type == "audio" }.orEmpty()

    private fun videoTracks(): List<DesktopMpvKernel.Track> =
        host.kernel?.tracks()?.filter { it.type == "video" }.orEmpty()

    private fun restore(active: DesktopMpvKernel) {
        val key = memoryKey()
        if (key.isEmpty()) return
        val audio = DesktopTrackMemory.load(key, DesktopTrackMemory.AUDIO)
        val video = DesktopTrackMemory.load(key, DesktopTrackMemory.VIDEO)
        if (audio == null && video == null) return
        val generation = host.playGeneration
        host.scope.launch {
            repeat(RESTORE_ATTEMPTS) {
                delay(RESTORE_DELAY_MS)
                if (generation != host.playGeneration || host.kernel !== active || active.isClosed()) return@launch
                val audioDone = audio == null || audioPicked || restoreAudio(active, key, audio)
                val videoDone = video == null || videoPicked || restoreVideo(active, key, video)
                if (audioDone && videoDone) return@launch
            }
            AppLog.i("echo-track-memory restore pending key=" + key)
        }
    }

    private fun restoreAudio(active: DesktopMpvKernel, key: String, fingerprint: String): Boolean {
        val tracks = active.tracks().filter { it.type == "audio" }
        if (tracks.isEmpty()) return false
        val index = DesktopTrackMemory.pick(tracks.map { audioFingerprint(it) }, fingerprint)
        if (index < 0) {
            AppLog.i("echo-track-memory miss audio key=" + key + " fp=" + fingerprint)
            return true
        }
        active.selectAudioTrack(tracks[index].id)
        AppLog.i("echo-track-memory restore audio fp=" + fingerprint + " id=" + tracks[index].id)
        return true
    }

    private fun restoreVideo(active: DesktopMpvKernel, key: String, fingerprint: String): Boolean {
        val tracks = active.tracks().filter { it.type == "video" }
        if (tracks.isEmpty()) return false
        val index = DesktopTrackMemory.pick(tracks.map { videoFingerprint(it) }, fingerprint)
        if (index < 0) {
            AppLog.i("echo-track-memory miss video key=" + key + " fp=" + fingerprint)
            return true
        }
        active.selectVideoTrack(tracks[index].id)
        AppLog.i("echo-track-memory restore video fp=" + fingerprint + " id=" + tracks[index].id)
        return true
    }

    private companion object {

        private const val RESTORE_DELAY_MS = 600L

        private const val RESTORE_ATTEMPTS = 5
    }
}
