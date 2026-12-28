package com.github.avbox.osc.ui.page

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.util.EpisodeText
import kotlin.math.roundToInt

sealed interface MediaProgressLabel {
    data class Episode(val current: Int, val total: Int) : MediaProgressLabel

    data class Percent(val percent: Int) : MediaProgressLabel

    data object NotWatched : MediaProgressLabel
}

data class MediaProgressState(
    val fraction: Float,
    val label: MediaProgressLabel?,
)

object MediaProgress {
    fun isNumberedEpisode(playNote: String?): Boolean =
        playNote.isNullOrEmpty() || EpisodeText.isNumberedEpisode(playNote)

    fun numberedEpisodeTotal(
        playNote: String?,
        note: String?,
        state: String?,
        totalEpisodes: Int?,
    ): Int? {
        if (!isNumberedEpisode(playNote)) return null
        return totalEpisodes ?: parseEpisodeTotal(note) ?: parseEpisodeTotal(state)
    }

    fun followEpisodeTotal(history: VodInfo?, totalEpisodes: Int?): Int? {
        if (history == null) return null
        return numberedEpisodeTotal(history.playNote, history.note, history.state, totalEpisodes)
    }

    fun episodeFraction(playIndex: Int, total: Int?): Float? {
        val eps = total ?: return null
        return (playIndex + 1).coerceIn(1, eps).toFloat() / eps
    }

    fun fraction(playedPercent: Int?, episodeFraction: Float?): Float =
        playedPercent?.let { it / 100f } ?: episodeFraction ?: 0f

    private fun episodeLabel(playIndex: Int, total: Int): MediaProgressLabel.Episode =
        MediaProgressLabel.Episode((playIndex + 1).coerceIn(1, total), total)

    private fun percentLabel(fraction: Float): MediaProgressLabel.Percent =
        MediaProgressLabel.Percent((fraction * 100).roundToInt())

    fun history(
        playIndex: Int,
        playNote: String?,
        note: String?,
        state: String?,
        totalEpisodes: Int?,
        playedPercent: Int?,
    ): MediaProgressState {
        val eps = numberedEpisodeTotal(playNote, note, state, totalEpisodes)
        val episodeFraction = episodeFraction(playIndex, eps)
        val barProgress = fraction(playedPercent, episodeFraction)
        val label = when {
            eps != null -> episodeLabel(playIndex, eps)
            playedPercent != null -> percentLabel(barProgress)
            else -> null
        }
        return MediaProgressState(barProgress, label)
    }

    fun follow(
        history: VodInfo?,
        totalEpisodes: Int?,
        playedPercent: Int?,
    ): MediaProgressState {
        val eps = followEpisodeTotal(history, totalEpisodes)
        val episodeFraction = history?.let { episodeFraction(it.playIndex, eps) }
        val barProgress = fraction(playedPercent, episodeFraction)
        val label = when {
            history != null && eps != null -> episodeLabel(history.playIndex, eps)
            playedPercent != null -> percentLabel(barProgress)
            history == null -> MediaProgressLabel.NotWatched
            else -> null
        }
        return MediaProgressState(barProgress, label)
    }
}
