package com.github.avbox.osc.player.state

import com.github.avbox.osc.player.core.PlayState

data class PipEligibility(
    val switchEnabled: Boolean,
    val supported: Boolean,
    val hasPage: Boolean,
    val isLiveMode: Boolean,
    val isCastPrepareOnly: Boolean,
    val isAudioOnlyContent: Boolean,
    val isConfirmedAudioOnly: Boolean,
    val hasVideoTrack: Boolean,
    val playState: PlayState,
)

fun canEnter(input: PipEligibility): Boolean =
    input.switchEnabled &&
        input.supported &&
        input.hasPage &&
        !input.isLiveMode &&
        !input.isCastPrepareOnly &&
        !input.isAudioOnlyContent &&
        !input.isConfirmedAudioOnly &&
        input.hasVideoTrack &&
        when (input.playState) {
            PlayState.PREPARING,
            PlayState.PREPARED,
            PlayState.BUFFERING,
            PlayState.BUFFERED,
            PlayState.PLAYING -> true

            PlayState.IDLE,
            PlayState.ERROR,
            PlayState.COMPLETED,
            PlayState.START_ABORT,
            PlayState.PAUSED -> false
        }

fun displaySize(width: Int, height: Int, rotationDegrees: Int): IntArray {
    val rotation = ((rotationDegrees % 360) + 360) % 360
    return if (rotation == 90 || rotation == 270) {
        intArrayOf(height, width)
    } else {
        intArrayOf(width, height)
    }
}

fun aspectRatio(width: Int, height: Int): IntArray {
    if (width <= 0 || height <= 0) return intArrayOf(16, 9)
    if (width.toLong() * 100L > height.toLong() * 239L) return intArrayOf(239, 100)
    if (width.toLong() * 239L < height.toLong() * 100L) return intArrayOf(100, 239)
    return intArrayOf(width, height)
}

fun hasFollowingEpisode(playIndex: Int, size: Int): Boolean =
    playIndex >= 0 && playIndex + 1 < size

fun hasPrecedingEpisode(playIndex: Int): Boolean = playIndex > 0
