package com.github.avbox.osc.ui

import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageRouteTest {

    @Test
    fun fromKey_roundTripsEveryRoute() {
        PageRoute.entries.forEach { route ->
            assertEquals(route, PageRoute.fromKey(route.key))
        }
    }

    @Test
    fun fromKey_returnsNullForUnknownOrMissingKey() {
        assertNull(PageRoute.fromKey(null))
        assertNull(PageRoute.fromKey(""))
        assertNull(PageRoute.fromKey("unknown"))
    }

    @Test
    fun keys_areUniqueAndStable() {
        assertEquals(PageRoute.entries.size, PageRoute.entries.map { it.key }.distinct().size)
        assertEquals(listOf("search", "theme", "play", "preference"), PageRoute.entries.map { it.key })
    }

    @Test
    fun searchRoute_declaresSoftInputAndSheetHost() {
        assertTrue(PageRoute.SEARCH.sheetHost)
        assertEquals(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
            PageRoute.SEARCH.softInput,
        )
        assertNull(PageRoute.THEME_SETTINGS.softInput)
        assertNull(PageRoute.PLAY_SETTINGS.softInput)
        assertNull(PageRoute.PREFERENCE_SETTINGS.softInput)
    }

    @Test
    fun themePlayAndPreferenceRoutes_skipLegacySheetHost() {
        assertEquals(
            listOf(PageRoute.THEME_SETTINGS, PageRoute.PLAY_SETTINGS, PageRoute.PREFERENCE_SETTINGS),
            PageRoute.entries.filterNot { it.sheetHost },
        )
    }

    @Test
    fun immersive_isDisabledForEveryRoute() {
        assertTrue(PageRoute.entries.none { it.immersive })
    }
}
