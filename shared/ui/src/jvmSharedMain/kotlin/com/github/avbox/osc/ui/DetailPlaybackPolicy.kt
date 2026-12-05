package com.github.avbox.osc.ui

enum class DetailPlaybackEntry {
    PlayCapsule,
    Episode,
    Line,
    Cast,
    ExitFullscreen,
    SwitchRollback,
    MusicReturn,
}

enum class DetailPlayEntryMode {
    Fullscreen,
    Inline;

    companion object {
        fun from(value: Int): DetailPlayEntryMode =
            entries.getOrElse(value) { Fullscreen }
    }
}

enum class DetailPlayMode {
    Detail,
    Inline,
    Fullscreen,
}

object DetailInlineGate {

    const val MIN_SMALLEST_WIDTH_DP = 600

    fun effectivePreference(
        preference: DetailPlayEntryMode,
        smallestWidthDp: Int,
        portrait: Boolean,
    ): DetailPlayEntryMode =
        if (preference == DetailPlayEntryMode.Inline && smallestWidthDp < MIN_SMALLEST_WIDTH_DP && portrait) {
            DetailPlayEntryMode.Inline
        } else {
            DetailPlayEntryMode.Fullscreen
        }
}

data class DetailPlaybackPlan(
    val startPlayback: Boolean,
    val targetMode: DetailPlayMode?,
    val stopPlayback: Boolean,
)

object DetailPlaybackPolicy {

    fun plan(
        entry: DetailPlaybackEntry,
        preference: DetailPlayEntryMode = DetailPlayEntryMode.Fullscreen,
        resumable: Boolean = false,
    ): DetailPlaybackPlan = when (entry) {
        DetailPlaybackEntry.PlayCapsule,
        DetailPlaybackEntry.Episode -> DetailPlaybackPlan(
            startPlayback = true,
            targetMode = if (preference == DetailPlayEntryMode.Inline) DetailPlayMode.Inline else DetailPlayMode.Fullscreen,
            stopPlayback = false,
        )

        DetailPlaybackEntry.SwitchRollback,
        DetailPlaybackEntry.MusicReturn -> DetailPlaybackPlan(
            startPlayback = resumable,
            targetMode = null,
            stopPlayback = false,
        )

        DetailPlaybackEntry.Line,
        DetailPlaybackEntry.Cast -> DetailPlaybackPlan(
            startPlayback = false,
            targetMode = null,
            stopPlayback = false,
        )

        DetailPlaybackEntry.ExitFullscreen -> DetailPlaybackPlan(
            startPlayback = false,
            targetMode = DetailPlayMode.Detail,
            stopPlayback = true,
        )
    }
}
