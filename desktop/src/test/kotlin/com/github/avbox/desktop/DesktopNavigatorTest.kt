package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopNavigatorTest {

    @Test
    fun pushAssignsDistinctEntryIds() {
        val navigator = DesktopNavigator(DesktopRoute.Home)
        navigator.push(DesktopRoute.Search("a"))
        navigator.push(DesktopRoute.Search("a"))
        assertEquals(3, navigator.depth)
        assertEquals(3, navigator.entryIds.size)
    }

    @Test
    fun popReturnsRouteAndKeepsRoot() {
        val navigator = DesktopNavigator(DesktopRoute.Home)
        navigator.push(DesktopRoute.Search("pref"))
        assertEquals(DesktopRoute.Search("pref"), navigator.pop())
        assertEquals(DesktopRoute.Home, navigator.current)
        assertNull(navigator.pop())
    }

    @Test
    fun entriesStayUniqueAfterRepush() {
        val navigator = DesktopNavigator(DesktopRoute.Home)
        navigator.push(DesktopRoute.Detail("1", "src"))
        val first = navigator.currentEntry.id
        navigator.pop()
        navigator.push(DesktopRoute.Detail("1", "src"))
        assertEquals(1, navigator.depth - 1)
        assertEquals(false, first == navigator.currentEntry.id)
    }
}
