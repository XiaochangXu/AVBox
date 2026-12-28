package com.github.avbox.desktop

import org.junit.Assert.assertFalse
import org.junit.Test

class DesktopBrowserTest {

    @Test
    fun rejectsNonHttpSchemesWithoutLaunching() {
        assertFalse(DesktopBrowser.open("file:///C:/Windows/win.ini"))
        assertFalse(DesktopBrowser.open("javascript:alert(1)"))
        assertFalse(DesktopBrowser.open(""))
    }
}
