package com.github.avbox.osc.ui.page

import com.github.avbox.osc.bean.VodInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaProgressTest {

    @Test
    fun historyPercentDrivesBarWhileEpisodeLabelStillWins() {
        val state = MediaProgress.history(
            playIndex = 0,
            playNote = "第1集",
            note = "全10集",
            state = "",
            totalEpisodes = null,
            playedPercent = 40,
        )
        assertEquals(0.4f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Episode(1, 10), state.label)
    }

    @Test
    fun historyPercentOnlyUsesPercentLabel() {
        val state = MediaProgress.history(
            playIndex = 0,
            playNote = "HD",
            note = null,
            state = null,
            totalEpisodes = null,
            playedPercent = 35,
        )
        assertEquals(0.35f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Percent(35), state.label)
    }

    @Test
    fun historyEpisodeFractionWhenPercentMissing() {
        val state = MediaProgress.history(
            playIndex = 2,
            playNote = "第3集",
            note = null,
            state = "全8集",
            totalEpisodes = null,
            playedPercent = null,
        )
        assertEquals(3f / 8f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Episode(3, 8), state.label)
    }

    @Test
    fun historyEpisodeIndexClampedToRange() {
        val high = MediaProgress.history(
            playIndex = 20,
            playNote = "第21集",
            note = null,
            state = null,
            totalEpisodes = 10,
            playedPercent = null,
        )
        assertEquals(1f, high.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Episode(10, 10), high.label)

        val low = MediaProgress.history(
            playIndex = -5,
            playNote = "第1集",
            note = null,
            state = null,
            totalEpisodes = 10,
            playedPercent = null,
        )
        assertEquals(0.1f, low.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Episode(1, 10), low.label)
    }

    @Test
    fun historyNonNumberedEpisodeDoesNotInferTotal() {
        val state = MediaProgress.history(
            playIndex = 1,
            playNote = "HD",
            note = "全10集",
            state = null,
            totalEpisodes = 10,
            playedPercent = null,
        )
        assertNull(state.label)
        assertEquals(0f, state.fraction, 0.0001f)
    }

    @Test
    fun historyNoProgressYieldsNoLabel() {
        val state = MediaProgress.history(
            playIndex = 0,
            playNote = null,
            note = null,
            state = null,
            totalEpisodes = null,
            playedPercent = null,
        )
        assertNull(state.label)
        assertEquals(0f, state.fraction, 0.0001f)
    }

    @Test
    fun historyEmptyPlayNoteCountsAsNumbered() {
        val state = MediaProgress.history(
            playIndex = 0,
            playNote = "",
            note = null,
            state = "更新至第4集",
            totalEpisodes = null,
            playedPercent = null,
        )
        assertEquals(0.25f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Episode(1, 4), state.label)
    }

    @Test
    fun followWithoutHistoryReportsNotWatched() {
        val state = MediaProgress.follow(history = null, totalEpisodes = 12, playedPercent = null)
        assertEquals(0f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.NotWatched, state.label)
    }

    @Test
    fun followWithoutHistoryButPercentReportsPercent() {
        val state = MediaProgress.follow(history = null, totalEpisodes = 12, playedPercent = 50)
        assertEquals(0.5f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Percent(50), state.label)
    }

    @Test
    fun followWithHistoryUsesEpisodeProgress() {
        val history = VodInfo(
            playIndex = 3,
            playNote = "第4集",
            note = "全20集",
        )
        val state = MediaProgress.follow(history = history, totalEpisodes = null, playedPercent = null)
        assertEquals(0.2f, state.fraction, 0.0001f)
        assertEquals(MediaProgressLabel.Episode(4, 20), state.label)
    }

    @Test
    fun followNumberedHistoryWithoutTotalHasNoLabel() {
        val history = VodInfo(
            playIndex = 2,
            playNote = "第3集",
        )
        val state = MediaProgress.follow(history = history, totalEpisodes = null, playedPercent = null)
        assertEquals(0f, state.fraction, 0.0001f)
        assertNull(state.label)
    }

    @Test
    fun followNonNumberedHistoryHasNoLabel() {
        val history = VodInfo(
            playIndex = 2,
            playNote = "正片",
            note = "全20集",
        )
        val state = MediaProgress.follow(history = history, totalEpisodes = 20, playedPercent = null)
        assertNull(state.label)
        assertEquals(0f, state.fraction, 0.0001f)
    }
}
