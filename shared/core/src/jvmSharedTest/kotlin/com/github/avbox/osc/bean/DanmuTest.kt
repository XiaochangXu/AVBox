package com.github.avbox.osc.bean

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmuTest {

    @Test
    fun parsesStandardXml() {
        val danmu = Danmu.fromXml("<i><d p=\"1.5,1,25,16777215\">hello</d><d p=\"2.5,1,25\">world</d></i>")
        assertEquals(2, danmu.getData().size)
        assertEquals("1.5,1,25,16777215", danmu.getData()[0].getParam())
        assertEquals("hello", danmu.getData()[0].getText())
    }

    @Test
    fun keepsIllegalEntityAsLiteral() {
        val danmu = Danmu.fromXml("<i><d p=\"1,1,25\">a & b</d></i>")
        assertEquals(1, danmu.getData().size)
        assertEquals("a & b", danmu.getData()[0].getText())
    }

    @Test
    fun fallsBackToTagScanWhenXmlIsBroken() {
        val danmu = Danmu.fromXml("<d p=\"1,1,25\">first</d><d p=\"2,1,25\">second</d>")
        assertEquals(2, danmu.getData().size)
        assertEquals("second", danmu.getData()[1].getText())
    }

    @Test
    fun returnsEmptyForBlankInput() {
        assertTrue(Danmu.fromXml(null).getData().isEmpty())
        assertTrue(Danmu.fromXml("").getData().isEmpty())
        assertTrue(Danmu.fromXml("<i></i>").getData().isEmpty())
    }
}
