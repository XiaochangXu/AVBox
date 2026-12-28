package com.github.avbox.osc.ui.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlatformToastTest {

    @Test
    fun drainsQueuedMessagesInOrder() {
        PlatformToast.drain()
        PlatformToast.show("a")
        PlatformToast.show("b", true)
        assertEquals(listOf("a", "b"), PlatformToast.drain())
        assertTrue(PlatformToast.drain().isEmpty())
    }

    @Test
    fun keepsOnlyBoundedPendingMessages() {
        PlatformToast.drain()
        repeat(40) { PlatformToast.show("m$it") }
        val messages = PlatformToast.drain()
        assertEquals(32, messages.size)
        assertEquals("m8", messages.first())
        assertEquals("m39", messages.last())
    }
}
