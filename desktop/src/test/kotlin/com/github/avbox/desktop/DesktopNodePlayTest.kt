package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopNodePlayTest {

    @Test
    fun recordsFlagAndId() {
        DesktopNodePlay.clear()
        try {
            DesktopNodePlay.record("线路A", "ep-1")
            assertEquals("线路A" to "ep-1", DesktopNodePlay.current())
        } finally {
            DesktopNodePlay.clear()
        }
    }

    @Test
    fun ignoresBlankId() {
        DesktopNodePlay.clear()
        try {
            DesktopNodePlay.record("线路A", "  ")
            assertNull("空 id 不得覆盖上一次记录", DesktopNodePlay.current())
        } finally {
            DesktopNodePlay.clear()
        }
    }
}
