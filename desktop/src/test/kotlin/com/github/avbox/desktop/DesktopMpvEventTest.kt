package com.github.avbox.desktop

import com.sun.jna.Memory
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopMpvEventTest {

    @Test
    fun endFileReasonReadsPayloadInt() {
        val payload = Memory(16)
        payload.setInt(0L, 2)
        val event = Memory(24)
        event.setInt(0L, DesktopMpv.EVENT_END_FILE)
        event.setPointer(16L, payload)
        assertEquals(2, DesktopMpv.eventEndFileReason(event))
    }

    @Test
    fun endFileReasonIsInvalidWithoutPayload() {
        val event = Memory(24)
        event.setInt(0L, DesktopMpv.EVENT_END_FILE)
        event.setPointer(16L, null)
        assertEquals(-1, DesktopMpv.eventEndFileReason(event))
    }

    @Test
    fun eventErrorStillReadsErrorField() {
        val event = Memory(24)
        event.setInt(0L, DesktopMpv.EVENT_END_FILE)
        event.setInt(4L, 7)
        assertEquals(7, DesktopMpv.eventError(event))
    }
}
