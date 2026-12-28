package com.github.avbox.osc.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarReleaseTargetTest {

    private fun target(
        preview: Int,
        pending: Int?,
        down: Int?,
        up: Int?,
        dragged: Boolean,
        skip: Int?,
    ): Int? = barReleaseTarget(preview, pending, down, up, dragged, skip)

    @Test
    fun clickOnSkippedSlotStillOpens() {
        assertEquals(2, target(preview = 0, pending = null, down = 2, up = 2, dragged = false, skip = 2) ?: -1)
    }

    @Test
    fun dragOntoSkippedSlotIsDropped() {
        assertNull(target(preview = 0, pending = null, down = 0, up = 2, dragged = true, skip = 2))
    }

    @Test
    fun dragFromSkippedSlotToPageSelectsThePage() {
        assertEquals(3, target(preview = 3, pending = 3, down = 2, up = 3, dragged = true, skip = 2) ?: -1)
    }

    @Test
    fun dragStoppingOnSkippedSlotFallsBackToLastPage() {
        assertEquals(1, target(preview = 1, pending = 1, down = 0, up = 2, dragged = true, skip = 2) ?: -1)
    }

    @Test
    fun dragReleasingOutsideTheBarFallsBackToLastPage() {
        assertEquals(3, target(preview = 3, pending = 3, down = 0, up = null, dragged = true, skip = 2) ?: -1)
    }

    @Test
    fun clickOnCurrentItemDoesNothing() {
        assertNull(target(preview = 1, pending = null, down = 1, up = 1, dragged = false, skip = 2))
    }

    @Test
    fun clickOnAnotherItemSelectsIt() {
        assertEquals(3, target(preview = 1, pending = null, down = 1, up = 3, dragged = false, skip = 2) ?: -1)
    }

    @Test
    fun withoutSkipSlotDragKeepsLegacyBehaviour() {
        assertEquals(2, target(preview = 0, pending = null, down = 0, up = 2, dragged = true, skip = null) ?: -1)
        assertEquals(2, target(preview = 2, pending = 2, down = 0, up = 2, dragged = true, skip = null) ?: -1)
    }
}
