package com.github.avbox.osc.ui

import androidx.compose.ui.graphics.Color
import com.github.avbox.osc.bean.DetailTmdbPersonState
import com.github.avbox.osc.bean.TmdbPerson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailMirrorRulesTest {

    @Test
    fun sourceSwitcherVisibleForNameChipsOrSearching() {
        assertFalse(detailShowSourceSwitcher(null, emptyList(), false))
        assertTrue(detailShowSourceSwitcher("source", emptyList(), false))
        assertTrue(detailShowSourceSwitcher(null, listOf(DetailSourceChip("a", "A")), false))
        assertTrue(detailShowSourceSwitcher(null, emptyList(), true))
    }

    @Test
    fun inlineMetaTrimsAndSkipsMissingParts() {
        assertEquals("第1集 · 2024 · 大陆", detailInlineMeta(" 第1集 ", 2024, " 大陆 "))
        assertEquals("2024", detailInlineMeta("", 2024, null))
        assertEquals("", detailInlineMeta(null, 0, null))
    }

    @Test
    fun heroHeightCapturedOnlyAtStableProgress() {
        assertFalse(detailHeroHeightCapture(0.5f, 500, 400))
        assertFalse(detailHeroHeightCapture(0f, 0, 0))
        assertTrue(detailHeroHeightCapture(0f, 500, 0))
        assertTrue(detailHeroHeightCapture(1f, 500, 400))
        assertTrue(detailHeroHeightCapture(0.5f, 500, 0))
    }

    @Test
    fun followInitialDaysFallsBackToSunday() {
        assertEquals(setOf(0), detailFollowInitialDays(null))
        assertEquals(setOf(0), detailFollowInitialDays(""))
        assertEquals(setOf(0), detailFollowInitialDays("8,-1"))
        assertEquals(setOf(1, 3, 5), detailFollowInitialDays("1,3,5"))
    }

    @Test
    fun heroRatingTextFormatsPositiveRatingsOnly() {
        assertEquals("8.1", detailHeroRatingText(8.1))
        assertNull(detailHeroRatingText(0.0))
        assertNull(detailHeroRatingText(null))
    }

    @Test
    fun heroTypeTokensSplitTrimAndDropEmptyParts() {
        assertEquals(listOf("动作", "科幻", "冒险"), detailHeroTypeTokens(" 动作, 科幻，冒险 "))
        assertEquals(emptyList<String>(), detailHeroTypeTokens(null))
        assertEquals(emptyList<String>(), detailHeroTypeTokens(" , ， "))
    }

    @Test
    fun heroMetaLineSkipsRatingNotesAndAppendsExtraType() {
        assertEquals("2024 · 大陆 · 动作", detailHeroMetaLine("8.1", 2024, "大陆", "动作"))
        assertEquals("更新至第1集 · 2024", detailHeroMetaLine("更新至第1集", 2024, null))
        assertEquals("", detailHeroMetaLine(null, 0, null))
    }

    @Test
    fun heroDescriptionPrefersNonBlankOverview() {
        assertEquals("overview", detailHeroDescriptionText("overview", "fallback"))
        assertEquals("fallback", detailHeroDescriptionText("  ", "fallback"))
        assertEquals("fallback", detailHeroDescriptionText(null, "fallback"))
        assertNull(detailHeroDescriptionText(null, " "))
    }

    @Test
    fun captionColorWhiteOnDarkOrFlat() {
        assertEquals(Color.White, detailCaptionColor(dark = true, flat = false))
        assertEquals(Color.White, detailCaptionColor(dark = false, flat = true))
        assertEquals(Color.Black, detailCaptionColor(dark = false, flat = false))
    }

    @Test
    fun logoModeFollowsPathAndTimeout() {
        assertEquals(DetailLogoMode.Hidden, detailLogoMode(null, waitExpired = false))
        assertEquals(DetailLogoMode.FallbackText, detailLogoMode(null, waitExpired = true))
        assertEquals(DetailLogoMode.FallbackText, detailLogoMode("", waitExpired = false))
        assertEquals(DetailLogoMode.Image, detailLogoMode("/logo.png", waitExpired = false))
    }

    @Test
    fun castPersonStateMatchesIdAndEpoch() {
        val person = TmdbPerson(
            name = "Actor",
            biography = "Bio",
            birthday = "1990-01-01",
            placeOfBirth = "City",
            profilePath = "/p.jpg",
        )
        val ready = DetailTmdbPersonState(id = 7, epoch = 2, person = person, loading = false)
        assertEquals(CastPersonState.Ready(null), castPersonState(ready, 0, 2))
        assertEquals(CastPersonState.Loading, castPersonState(null, 7, 2))
        assertEquals(CastPersonState.Loading, castPersonState(ready, 8, 2))
        assertEquals(CastPersonState.Loading, castPersonState(ready, 7, 3))
        assertEquals(CastPersonState.Loading, castPersonState(ready.copy(loading = true), 7, 2))
        assertEquals(CastPersonState.Ready(person), castPersonState(ready, 7, 2))
    }

    @Test
    fun castPersonDisplayHelpersMatchFallbacks() {
        assertEquals("Actor", castPersonDisplayName("Actor", "Fallback"))
        assertEquals("Fallback", castPersonDisplayName(" ", "Fallback"))
        assertEquals("/p.jpg", castPersonAvatarPath("/p.jpg", "/fallback.jpg"))
        assertEquals("/fallback.jpg", castPersonAvatarPath("", "/fallback.jpg"))
        assertEquals("1990-01-01 · City", castPersonMeta("1990-01-01", "City"))
        assertEquals("City", castPersonMeta("", "City"))
    }
}
