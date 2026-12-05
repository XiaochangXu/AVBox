package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.SourceChannel
import com.github.avbox.osc.sourcedata.SourceQueries
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SourceQueriesLinkTest {

    @Test
    fun sourceChannelReplaysLastValue() = runBlocking {
        val channel = SourceChannel<String?>()
        channel.postValue("a")
        assertEquals("a", channel.flow.first())
    }

    @Test
    fun createReturnsTheInstalledFactory() {
        val marker = DesktopSourceQueries()
        SourceQueries.install { marker }
        assertSame("create() 必须返回已安装的工厂产物", marker, SourceQueries.create())
    }
}
