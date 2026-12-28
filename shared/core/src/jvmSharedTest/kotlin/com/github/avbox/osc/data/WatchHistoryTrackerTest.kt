package com.github.avbox.osc.data

import com.github.avbox.osc.bean.VodInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchHistoryTrackerTest {

    private fun vod(id: String = "v1", sourceKey: String? = "s1"): VodInfo =
        VodInfo(id = id, sourceKey = sourceKey, playFlag = "线路A", playIndex = 0)

    private fun WatchHistoryTracker.step(
        at: Long,
        playing: Boolean = true,
        token: String? = "k1",
        vod: VodInfo? = vod(),
        sourceKey: String? = "s1",
    ): WatchHistoryTracker.Result = update(token, sourceKey, vod, playing, at)

    @Test
    fun writesAtExactlyThreeSecondsAndSchedulesExactRemainingDelay() {
        val tracker = WatchHistoryTracker()
        assertEquals(3_000L, tracker.step(0L).nextDelayMs)
        assertEquals(1_500L, tracker.step(1_500L).nextDelayMs)
        val almost = tracker.step(2_999L)
        assertNull(almost.action)
        assertEquals(1L, almost.nextDelayMs)

        val hit = tracker.step(3_000L)
        assertEquals(WatchHistoryTracker.Action.WRITE, hit.action)
        assertEquals("s1", hit.sourceKey)
        assertEquals("v1", hit.vod?.id)
        assertNull(hit.nextDelayMs)
    }

    @Test
    fun neverWritesBelowThresholdEvenWhenTimerFiresLateWhilePaused() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        assertNull(tracker.step(2_999L, playing = false).action)
        assertNull(tracker.step(10_000L, playing = false).action)
        assertNull(tracker.step(100_000L, playing = false).action)

        val resumed = tracker.step(100_000L, playing = true)
        assertNull(resumed.action)
        assertEquals(1L, resumed.nextDelayMs)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(100_001L).action)
    }

    @Test
    fun bufferingWallTimeIsNotCountedAsWatchTime() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        tracker.step(2_000L, playing = false)
        assertEquals(1_000L, tracker.step(102_000L, playing = true).nextDelayMs)
        assertNull(tracker.step(102_999L).action)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(103_000L).action)
    }

    @Test
    fun splitsAndRejoinsAcrossPausesCountOnlyEffectivePlayingTime() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        tracker.step(1_000L, playing = false)
        tracker.step(50_000L, playing = true)
        assertEquals(1L, tracker.step(51_999L).nextDelayMs)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(52_000L).action)
    }

    @Test
    fun afterWriteDoesNotWriteAgainAndTouchesOnlyAfterInterval() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(3_000L).action)
        assertNull(tracker.step(3_100L).action)
        assertNull(tracker.step(62_999L).action)
        assertNull(tracker.step(62_999L).nextDelayMs)

        val touch = tracker.step(63_000L)
        assertEquals(WatchHistoryTracker.Action.TOUCH, touch.action)
        assertNull(touch.nextDelayMs)
        assertNull(tracker.step(63_001L).action)
    }

    @Test
    fun pauseTouchesRecordedRowAtMostOnceUntilNextPlaybackSegment() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(3_000L).action)

        val pauseTouch = tracker.step(20_000L, playing = false)
        assertEquals(WatchHistoryTracker.Action.TOUCH, pauseTouch.action)
        assertNull(tracker.step(30_000L, playing = false).action)
        assertNull(tracker.step(100_000L, playing = false).action)

        tracker.step(100_000L, playing = true)
        assertEquals(WatchHistoryTracker.Action.TOUCH, tracker.step(106_000L, playing = false).action)
        assertNull(tracker.step(106_001L, playing = false).action)
    }

    @Test
    fun pauseNeverTouchesUnrecordedShortSegment() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        assertNull(tracker.step(2_999L, playing = false).action)
        assertNull(tracker.step(60_000L, playing = false).action)
    }

    @Test
    fun switchingEpisodesResetsPartialProgressAndRecordedState() {
        val tracker = WatchHistoryTracker()
        val vodA = vod("a")
        val vodB = vod("b")
        tracker.step(0L, token = "A", vod = vodA)
        assertNull(tracker.step(2_500L, token = "A", vod = vodA).action)

        val bStart = tracker.step(2_500L, token = "B", vod = vodB)
        assertNull(bStart.action)
        assertEquals(3_000L, bStart.nextDelayMs)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(5_500L, token = "B", vod = vodB).action)

        val backToA = tracker.step(6_000L, token = "A", vod = vodA)
        assertNull(backToA.action)
        assertEquals(3_000L, backToA.nextDelayMs)
        assertNull(tracker.step(8_999L, token = "A", vod = vodA).action)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(9_000L, token = "A", vod = vodA).action)
    }

    @Test
    fun invalidOrEmptyIdentityNeverAccumulatesOrWrites() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        assertNull(tracker.step(1_000L, token = null).action)
        assertEquals(3_000L, tracker.step(10_000L).nextDelayMs)

        assertNull(tracker.update("", "s1", vod(), true, 20_000L).action)
        assertNull(tracker.update("k1", null, vod(sourceKey = ""), true, 20_000L).action)
        assertNull(tracker.update("k1", "s1", vod(id = ""), true, 20_000L).action)
        assertNull(tracker.update("k1", "s1", null, true, 20_000L).action)
        assertEquals(3_000L, tracker.step(40_000L).nextDelayMs)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(43_000L).action)
    }

    @Test
    fun resetClearsAccumulatedTimeForSameToken() {
        val tracker = WatchHistoryTracker()
        tracker.step(0L)
        tracker.step(2_500L)
        tracker.reset()
        assertEquals(3_000L, tracker.step(2_500L).nextDelayMs)
        assertNull(tracker.step(5_499L).action)
        assertEquals(WatchHistoryTracker.Action.WRITE, tracker.step(5_500L).action)
    }

    @Test
    fun prefersSessionSourceKeyAndFallsBackToVodSourceKey() {
        val tracker = WatchHistoryTracker()
        val vod = vod(sourceKey = "vod-src")
        assertNull(tracker.update("k1", "session-src", vod, true, 0L).action)
        assertEquals("session-src", tracker.update("k1", "session-src", vod, true, 3_000L).sourceKey)

        val fallback = WatchHistoryTracker()
        fallback.update("k1", "", vod, true, 0L)
        assertEquals("vod-src", fallback.update("k1", "", vod, true, 3_000L).sourceKey)
    }
}
