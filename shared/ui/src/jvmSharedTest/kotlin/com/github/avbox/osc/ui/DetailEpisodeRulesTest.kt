package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.VodInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailEpisodeRulesTest {

    @Test
    fun fallbackNumberFollowsReverseFlag() {
        assertEquals(1, episodeFallbackNumber(5, 0, reversed = false))
        assertEquals(5, episodeFallbackNumber(5, 0, reversed = true))
        assertEquals(3, episodeFallbackNumber(5, 2, reversed = true))
    }

    @Test
    fun displayNumbersPreferExtractedPositiveNumber() {
        val numbers = listOf(3, 0, -1, 8)
        assertEquals(
            listOf(3, 4, 3, 8, 1),
            episodeDisplayNumbers(numbers, episodeCount = 5, reversed = true),
        )
    }

    @Test
    fun extractEpisodeNumbersReadsEachSeriesName() {
        val episodes = listOf(
            VodInfo.VodSeries(name = "第01集"),
            VodInfo.VodSeries(name = "第2集"),
            VodInfo.VodSeries(name = null),
        )
        assertEquals(listOf(1, 2, -1), episodeNumbersOf(episodes))
    }

    @Test
    fun sheetGroupCountUsesEpisodeThresholds() {
        assertEquals(20, episodeSheetGroupCount(20))
        assertEquals(20, episodeSheetGroupCount(100))
        assertEquals(60, episodeSheetGroupCount(101))
        assertEquals(60, episodeSheetGroupCount(400))
        assertEquals(120, episodeSheetGroupCount(401))
    }

    @Test
    fun sheetGroupsUseGroupsOnlyAboveThreshold() {
        assertEquals(emptyList<String>(), episodeSheetGroups(20))
        assertEquals(
            listOf("1 - 20", "21 - 40", "41 - 45"),
            episodeSheetGroups(45),
        )
        assertEquals(
            listOf("1 - 20", "21 - 40"),
            episodeSheetGroups(40),
        )
    }

    @Test
    fun maxNameUnitsUsesFallbackIndexForBlankNames() {
        assertEquals(1f, episodeMaxNameUnits(emptyList()))
        assertEquals(0.6f, episodeMaxNameUnits(listOf(null, "")), 0.0001f)
        assertEquals(episodeNameUnits("第01集"), episodeMaxNameUnits(listOf("第01集", null, "")), 0.0001f)
    }

    @Test
    fun autoScrollTargetClampsAndRejectsInvalid() {
        assertNull(episodeAutoScrollTarget(-1, 5))
        assertNull(episodeAutoScrollTarget(0, 0))
        assertEquals(0, episodeAutoScrollTarget(0, 5))
        assertEquals(4, episodeAutoScrollTarget(9, 5))
    }

    @Test
    fun autoScrollBlockedOnlyOnReverseChangeWithoutReplace() {
        assertFalse(episodeAutoScrollBlocked(listReplaced = true, reverseChanged = true))
        assertFalse(episodeAutoScrollBlocked(listReplaced = false, reverseChanged = false))
        assertTrue(episodeAutoScrollBlocked(listReplaced = false, reverseChanged = true))
    }
}
