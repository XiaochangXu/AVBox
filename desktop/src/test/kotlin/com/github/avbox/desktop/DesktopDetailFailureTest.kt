package com.github.avbox.desktop

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopDetailFailureTest {

    @After
    fun tearDown() {
        DesktopDetailFailure.clear()
    }

    @Test
    fun consumeReturnsMessageForMatchingSource() {
        DesktopDetailFailure.record("wencai", "timeout of 15000ms exceeded")
        assertEquals("timeout of 15000ms exceeded", DesktopDetailFailure.consume("wencai"))
        assertNull("读一次即消费", DesktopDetailFailure.consume("wencai"))
    }

    @Test
    fun consumeIgnoresOtherSource() {
        DesktopDetailFailure.record("wencai", "timeout of 15000ms exceeded")
        assertNull(DesktopDetailFailure.consume("wogg"))
        assertEquals("timeout of 15000ms exceeded", DesktopDetailFailure.consume("wencai"))
    }

    @Test
    fun clearDropsPendingMessage() {
        DesktopDetailFailure.record("wencai", "源服务无响应")
        DesktopDetailFailure.clear()
        assertNull(DesktopDetailFailure.consume("wencai"))
    }

    @Test
    fun blankMessagesAreIgnored() {
        DesktopDetailFailure.record("wencai", "   ")
        DesktopDetailFailure.record("", "源服务无响应")
        assertNull(DesktopDetailFailure.consume("wencai"))
    }
}
