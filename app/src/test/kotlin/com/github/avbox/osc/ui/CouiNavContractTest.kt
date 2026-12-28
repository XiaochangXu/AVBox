package com.github.avbox.osc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CouiNavContractTest {

    private val pageCount = 4

    @Test
    fun liveSlot_sitsBetweenRecordsAndFollowing() {
        assertEquals(2, CouiNavContract.liveSlot(pageCount))
    }

    @Test
    fun selectedIndex_skipsTheLiveSlot() {
        val expected = listOf(0, 1, 3, 4)
        repeat(pageCount) { page ->
            assertEquals(expected[page], CouiNavContract.navBarState(page, pageCount, false).selectedIndex)
        }
    }

    @Test
    fun hidingLive_fallsBackToIdentityIndex() {
        repeat(pageCount) { page ->
            assertEquals(page, CouiNavContract.navBarState(page, pageCount, true).selectedIndex)
        }
    }

    @Test
    fun liveVisible_isPureNegation() {
        assertTrue(CouiNavContract.navBarState(0, pageCount, false).liveVisible)
        assertFalse(CouiNavContract.navBarState(0, pageCount, true).liveVisible)
    }

    @Test
    fun itemCount_addsExactlyOneLiveEntry() {
        assertEquals(pageCount + 1, CouiNavContract.navBarState(0, pageCount, false).itemCount)
        assertEquals(pageCount, CouiNavContract.navBarState(0, pageCount, true).itemCount)
    }

    @Test
    fun liveIndex_pointsAtTheGapBetweenPages() {
        val shown = CouiNavContract.navBarState(0, pageCount, false)
        assertEquals(CouiNavContract.liveSlot(pageCount), shown.liveIndex)
        assertNull(CouiNavContract.pageForItemIndex(shown.liveIndex, pageCount, true))
    }

    @Test
    fun pageForItemIndex_invertsSelectionForEveryPage() {
        repeat(pageCount) { page ->
            val shown = CouiNavContract.navBarState(page, pageCount, false)
            assertEquals(page, CouiNavContract.pageForItemIndex(shown.selectedIndex, pageCount, true))
            val hidden = CouiNavContract.navBarState(page, pageCount, true)
            assertEquals(page, CouiNavContract.pageForItemIndex(hidden.selectedIndex, pageCount, false))
        }
    }

    @Test
    fun everyItemIndexMapsToAPageExceptTheLiveSlot() {
        val state = CouiNavContract.navBarState(0, pageCount, false)
        repeat(state.itemCount) { index ->
            val page = CouiNavContract.pageForItemIndex(index, pageCount, true)
            if (index == state.liveIndex) assertNull(page) else assertNotNull(page)
        }
    }

    @Test
    fun outOfRangeIndex_isNotAPage() {
        assertNull(CouiNavContract.pageForItemIndex(-1, pageCount, true))
        assertNull(CouiNavContract.pageForItemIndex(pageCount + 1, pageCount, true))
        assertNull(CouiNavContract.pageForItemIndex(pageCount, pageCount, false))
    }

    @Test
    fun outOfRangePage_isClamped() {
        assertEquals(0, CouiNavContract.navBarState(-1, pageCount, false).selectedIndex)
        assertEquals(pageCount, CouiNavContract.navBarState(pageCount, pageCount, false).selectedIndex)
    }

    @Test
    fun pageChangeIsAnimated_isNegation() {
        assertTrue(CouiNavContract.pageChangeIsAnimated(false))
        assertFalse(CouiNavContract.pageChangeIsAnimated(true))
    }

    @Test
    fun dragSkipIndex_isTheLiveSlotOnlyWhenVisible() {
        val shown = CouiNavContract.navBarState(0, pageCount, false)
        assertEquals(shown.liveIndex, CouiNavContract.dragSkipIndex(shown) ?: -1)
        assertNull(CouiNavContract.dragSkipIndex(CouiNavContract.navBarState(0, pageCount, true)))
    }

    @Test
    fun dragSkipIndex_neverPointsAtAPage() {
        repeat(pageCount) { page ->
            val state = CouiNavContract.navBarState(page, pageCount, false)
            val skip = CouiNavContract.dragSkipIndex(state) ?: -1
            assertNull(CouiNavContract.pageForItemIndex(skip, pageCount, true))
            assertTrue(skip != state.selectedIndex)
        }
    }

    @Test
    fun navPageSource_transitionWins() {
        assertEquals(NavPageSource.TRANSITION, CouiNavContract.navPageSource(isHome = true, transitioning = true))
        assertEquals(NavPageSource.TRANSITION, CouiNavContract.navPageSource(isHome = false, transitioning = true))
    }

    @Test
    fun navPageSource_steadyHomeUsesHomeSource() {
        assertEquals(NavPageSource.HOME, CouiNavContract.navPageSource(isHome = true, transitioning = false))
    }

    @Test
    fun navPageSource_steadyOtherPagesUseOwnSource() {
        assertEquals(NavPageSource.PAGE, CouiNavContract.navPageSource(isHome = false, transitioning = false))
    }

    @Test
    fun navPageSource_unrecordedTargetStaysOnTransition() {
        assertEquals(
            NavPageSource.TRANSITION,
            CouiNavContract.navPageSource(isHome = true, transitioning = false, targetRecorded = false),
        )
        assertEquals(
            NavPageSource.TRANSITION,
            CouiNavContract.navPageSource(isHome = false, transitioning = false, targetRecorded = false),
        )
    }

    @Test
    fun navPageSource_recordedTargetUsesSteadySource() {
        assertEquals(
            NavPageSource.HOME,
            CouiNavContract.navPageSource(isHome = true, transitioning = false, targetRecorded = true),
        )
        assertEquals(
            NavPageSource.PAGE,
            CouiNavContract.navPageSource(isHome = false, transitioning = false, targetRecorded = true),
        )
    }
}
