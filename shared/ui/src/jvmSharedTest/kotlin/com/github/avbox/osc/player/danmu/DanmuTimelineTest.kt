package com.github.avbox.osc.player.danmu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmuTimelineTest {

    private fun item(
        timeMs: Long,
        mode: DanmuMode = DanmuMode.SCROLL_RL,
        text: String = "t",
    ): DanmuItem = DanmuItem(timeMs, mode, 1f, 0, text)

    private fun config(
        maxLine: Int = 2,
        widthOf: (DanmuItem) -> Float = { 100f },
    ): DanmuTimeline.Config = DanmuTimeline.Config(
        maxLine = maxLine,
        scrollDurationMs = 4000L,
        viewportWidth = 1000f,
        widthOf = widthOf,
    )

    @Test
    fun scrollLanesAreAssignedInOrder() {
        val timeline = DanmuTimeline(listOf(item(0L, text = "a"), item(0L, text = "b")), config())
        val active = timeline.activeAt(0L)
        assertEquals(2, active.size)
        assertEquals(0, active[0].lane)
        assertEquals(1, active[1].lane)
    }

    @Test
    fun exhaustedLanesDropItems() {
        val timeline = DanmuTimeline(
            listOf(item(0L, text = "a"), item(0L, text = "b"), item(0L, text = "c")),
            config(),
        )
        assertEquals(2, timeline.activeAt(0L).size)
    }

    @Test
    fun followRequiresTailInside() {
        val timeline = DanmuTimeline(
            listOf(item(0L), item(100L), item(1000L)),
            config(maxLine = 1),
        )
        assertEquals(1, timeline.activeAt(0L).size)
        assertEquals(1, timeline.activeAt(100L).size)
        assertEquals(2, timeline.activeAt(1000L).size)
    }

    @Test
    fun fasterWideItemWaitsForPreviousToClear() {
        val timeline = DanmuTimeline(
            listOf(item(0L, text = "narrow"), item(1000L, text = "wide"), item(3000L, text = "wide")),
            config(maxLine = 1) { if (it.text == "wide") 500f else 100f },
        )
        assertEquals(1, timeline.activeAt(0L).size)
        assertEquals(1, timeline.activeAt(1000L).size)
        assertEquals(2, timeline.activeAt(3000L).size)
    }

    @Test
    fun topLaneFreesAfterFixedDuration() {
        val timeline = DanmuTimeline(
            listOf(
                item(0L, DanmuMode.TOP),
                item(0L, DanmuMode.TOP),
                item(0L, DanmuMode.TOP),
                item(DanmuTimeline.FIXED_DURATION_MS, DanmuMode.TOP),
            ),
            config(),
        )
        assertEquals(2, timeline.activeAt(0L).size)
        val active = timeline.activeAt(DanmuTimeline.FIXED_DURATION_MS)
        assertEquals(1, active.size)
        assertEquals(DanmuTimeline.FIXED_DURATION_MS, active[0].startMs)
        assertEquals(3800L, active[0].durationMs)
    }

    @Test
    fun bottomItemsAreNeverActive() {
        val timeline = DanmuTimeline(listOf(item(0L, DanmuMode.BOTTOM)), config())
        assertTrue(timeline.activeAt(0L).isEmpty())
    }

    @Test
    fun specialEntriesUseLaneMinusOne() {
        val motion = SpecialMotion(
            beginX = 0f,
            beginY = 0f,
            endX = 0f,
            endY = 0f,
            beginAlpha = 1f,
            endAlpha = 1f,
            durationMs = 2000L,
            translationDurationMs = 2000L,
            translationDelayMs = 0L,
            rotateZ = 0f,
            rotateY = 0f,
            quadraticEaseOut = false,
            path = null,
        )
        val special = DanmuItem(0L, DanmuMode.SPECIAL, 1f, 0, "s", motion)
        val timeline = DanmuTimeline(listOf(special), config())
        val active = timeline.activeAt(0L)
        assertEquals(1, active.size)
        assertEquals(-1, active[0].lane)
        assertEquals(2000L, active[0].durationMs)
    }

    @Test
    fun expiredEntriesAreRemoved() {
        val timeline = DanmuTimeline(listOf(item(0L)), config())
        assertEquals(1, timeline.activeAt(0L).size)
        assertTrue(timeline.activeAt(4000L).isEmpty())
    }

    @Test
    fun seekRebuildsFromWindowWithoutReplay() {
        val items = (0..10).map { item(it * 1000L, text = "t$it") }
        val timeline = DanmuTimeline(items, config())
        assertEquals(1, timeline.activeAt(0L).size)
        timeline.seekTo(10_000L)
        val active = timeline.activeAt(10_000L)
        assertEquals(4, active.size)
        assertTrue(active.all { it.startMs >= 7000L })
    }

    @Test
    fun startPositionSkipsEarlierItems() {
        val items = (0..10).map { item(it * 1000L, text = "t$it") }
        val timeline = DanmuTimeline(items, config(), startPositionMs = 10_000L)
        val active = timeline.activeAt(10_000L)
        assertEquals(4, active.size)
        assertTrue(active.all { it.startMs >= 7000L })
    }

    @Test
    fun firstActiveAtWithoutStartPositionSkipsEarlierItems() {
        val items = (0..10).map { item(it * 1000L, text = "t$it") }
        var measured = 0
        val timeline = DanmuTimeline(items, config { measured++; 100f })
        measured = 0
        val active = timeline.activeAt(10_000L)
        assertEquals(4, active.size)
        assertTrue(active.all { it.startMs >= 7000L })
        assertEquals(5, measured)
    }

    @Test
    fun backwardPositionTriggersSeek() {
        val timeline = DanmuTimeline(listOf(item(0L), item(1000L)), config())
        assertEquals(2, timeline.activeAt(1000L).size)
        val active = timeline.activeAt(0L)
        assertEquals(1, active.size)
        assertEquals(0L, active[0].startMs)
    }

    @Test
    fun xAtScrollRightToLeft() {
        val timeline = DanmuTimeline(listOf(item(0L)), config())
        val entry = timeline.activeAt(0L).first()
        assertEquals(1000f, timeline.xAt(entry, 0L), 0.01f)
        assertEquals(450f, timeline.xAt(entry, 2000L), 0.01f)
        assertEquals(-100f, timeline.xAt(entry, 4000L), 0.01f)
    }

    @Test
    fun xAtScrollLeftToRight() {
        val timeline = DanmuTimeline(listOf(item(0L, DanmuMode.SCROLL_LR)), config())
        val entry = timeline.activeAt(0L).first()
        assertEquals(-100f, timeline.xAt(entry, 0L), 0.01f)
        assertEquals(175f, timeline.xAt(entry, 1000L), 0.01f)
    }

    @Test
    fun xAtFixedIsCentered() {
        val timeline = DanmuTimeline(listOf(item(0L, DanmuMode.TOP)), config())
        val entry = timeline.activeAt(0L).first()
        assertEquals(450f, timeline.xAt(entry, 0L), 0.01f)
        assertEquals(450f, timeline.xAt(entry, 2000L), 0.01f)
    }
}
