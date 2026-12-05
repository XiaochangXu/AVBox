package com.github.avbox.desktop

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopPlayFailureTest {

    @After
    fun tearDown() {
        DesktopPlayFailure.clear()
    }

    @Test
    fun consumeReturnsMessageForMatchingSource() {
        DesktopPlayFailure.record("wogg", "还没有配置夸克 Cookie，请先去配置中心登录夸克")
        assertEquals("还没有配置夸克 Cookie，请先去配置中心登录夸克", DesktopPlayFailure.consume("wogg"))
        assertNull("读一次即消费", DesktopPlayFailure.consume("wogg"))
    }

    @Test
    fun consumeIgnoresOtherSource() {
        DesktopPlayFailure.record("wogg", "缺少 Cookie")
        assertNull(DesktopPlayFailure.consume("libvio"))
        assertEquals("缺少 Cookie", DesktopPlayFailure.consume("wogg"))
    }

    @Test
    fun clearDropsPendingMessage() {
        DesktopPlayFailure.record("wogg", "缺少 Cookie")
        DesktopPlayFailure.clear()
        assertNull(DesktopPlayFailure.consume("wogg"))
    }

    @Test
    fun blankMessagesAreIgnored() {
        DesktopPlayFailure.record("wogg", "   ")
        DesktopPlayFailure.record("", "缺少 Cookie")
        assertNull(DesktopPlayFailure.consume("wogg"))
    }
}
