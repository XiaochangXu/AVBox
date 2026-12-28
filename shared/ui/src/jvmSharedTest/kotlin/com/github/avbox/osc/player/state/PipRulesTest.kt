package com.github.avbox.osc.player.state

import com.github.avbox.osc.player.core.PlayState
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PipRulesTest {

    private fun eligible(
        playState: PlayState = PlayState.PLAYING,
        transform: PipEligibility.() -> PipEligibility = { this },
    ): PipEligibility = PipEligibility(
        switchEnabled = true,
        supported = true,
        hasPage = true,
        isLiveMode = false,
        isCastPrepareOnly = false,
        isAudioOnlyContent = false,
        isConfirmedAudioOnly = false,
        hasVideoTrack = true,
        playState = playState,
    ).transform()

    @Test
    fun canEnter_acceptsOnlyActiveVideoStates() {
        val accepted = setOf(
            PlayState.PREPARING,
            PlayState.PREPARED,
            PlayState.BUFFERING,
            PlayState.BUFFERED,
            PlayState.PLAYING,
        )
        PlayState.entries.forEach { state ->
            if (state in accepted) {
                assertTrue(state.name, canEnter(eligible(playState = state)))
            } else {
                assertFalse(state.name, canEnter(eligible(playState = state)))
            }
        }
    }

    @Test
    fun canEnter_rejectsEveryIneligibleCondition() {
        val cases = listOf(
            eligible { copy(switchEnabled = false) },
            eligible { copy(supported = false) },
            eligible { copy(hasPage = false) },
            eligible { copy(isLiveMode = true) },
            eligible { copy(isCastPrepareOnly = true) },
            eligible { copy(isAudioOnlyContent = true) },
            eligible { copy(isConfirmedAudioOnly = true) },
            eligible { copy(hasVideoTrack = false) },
        )
        cases.forEach { assertFalse(canEnter(it)) }
    }

    @Test
    fun displaySize_swapsOnlyForQuarterTurns() {
        assertArrayEquals(intArrayOf(1920, 1080), displaySize(1920, 1080, 0))
        assertArrayEquals(intArrayOf(1080, 1920), displaySize(1920, 1080, 90))
        assertArrayEquals(intArrayOf(1920, 1080), displaySize(1920, 1080, 180))
        assertArrayEquals(intArrayOf(1080, 1920), displaySize(1920, 1080, 270))
        assertArrayEquals(intArrayOf(1080, 1920), displaySize(1920, 1080, -90))
    }

    @Test
    fun aspectRatio_preservesValidRatioAndClampsExtremes() {
        assertArrayEquals(intArrayOf(1920, 1080), aspectRatio(1920, 1080))
        assertArrayEquals(intArrayOf(239, 100), aspectRatio(2391, 1000))
        assertArrayEquals(intArrayOf(100, 239), aspectRatio(1000, 2391))
        assertArrayEquals(intArrayOf(239, 100), aspectRatio(4000, 1000))
        assertArrayEquals(intArrayOf(100, 239), aspectRatio(1000, 4000))
    }

    @Test
    fun aspectRatio_fallsBackForInvalidSize() {
        assertArrayEquals(intArrayOf(16, 9), aspectRatio(0, 0))
        assertArrayEquals(intArrayOf(16, 9), aspectRatio(-1, 1080))
        assertArrayEquals(intArrayOf(16, 9), aspectRatio(1920, -1))
    }

    @Test
    fun hasFollowingEpisode_onlyBeforeLastEntry() {
        assertTrue(hasFollowingEpisode(0, 3))
        assertTrue(hasFollowingEpisode(1, 3))
        assertFalse(hasFollowingEpisode(2, 3))
        assertFalse(hasFollowingEpisode(0, 1))
        assertFalse(hasFollowingEpisode(0, 0))
        assertFalse(hasFollowingEpisode(-1, 3))
    }

    @Test
    fun hasPrecedingEpisode_onlyAfterFirstEntry() {
        assertFalse(hasPrecedingEpisode(0))
        assertTrue(hasPrecedingEpisode(1))
        assertTrue(hasPrecedingEpisode(5))
        assertFalse(hasPrecedingEpisode(-1))
    }
}
