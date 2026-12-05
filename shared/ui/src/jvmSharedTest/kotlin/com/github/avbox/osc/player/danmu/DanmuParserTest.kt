package com.github.avbox.osc.player.danmu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DanmuParserTest {

    @Test
    fun scrollItemKeepsParamFields() {
        val item = DanmuParser.parseOne("12.5,1,25,16777215,ignored", "hello")
        assertNotNull(item)
        val parsed = requireNotNull(item)
        assertEquals(12_500L, parsed.timeMs)
        assertEquals(DanmuMode.SCROLL_RL, parsed.mode)
        assertEquals(1f, parsed.sizeFactor, 0.0001f)
        assertEquals(0xFFFFFFFF.toInt(), parsed.color)
        assertEquals("hello", parsed.text)
        assertNull(parsed.special)
    }

    @Test
    fun colorInThirdFieldWithSourceTagIsAccepted() {
        val item = requireNotNull(DanmuParser.parseOne("0.00,1,16777215,[qq]", "hi"))
        assertEquals(0L, item.timeMs)
        assertEquals(DanmuMode.SCROLL_RL, item.mode)
        assertEquals(1f, item.sizeFactor, 0.0001f)
        assertEquals(0xFFFFFFFF.toInt(), item.color)
        assertEquals("hi", item.text)
    }

    @Test
    fun shortParamIsDropped() {
        assertNull(DanmuParser.parseOne("1,1,1", "hello"))
    }

    @Test
    fun nonNumericParamIsDropped() {
        assertNull(DanmuParser.parseOne("abc,1,1,16777215", "hello"))
        assertNull(DanmuParser.parseOne("1,1,x,16777215", "hello"))
        assertNull(DanmuParser.parseOne("1,1,1,xyz", "hello"))
    }

    @Test
    fun unsupportedModesAreDropped() {
        assertNull(DanmuParser.parseOne("1,2,1,16777215", "hello"))
        assertNull(DanmuParser.parseOne("1,3,1,16777215", "hello"))
        assertNull(DanmuParser.parseOne("1,0,1,16777215", "hello"))
        assertNull(DanmuParser.parseOne("1,8,1,16777215", "hello"))
    }

    @Test
    fun modeMapsFollowFlameConstants() {
        assertEquals(DanmuMode.SCROLL_RL, requireNotNull(DanmuParser.parseOne("1,1,1,16777215", "a")).mode)
        assertEquals(DanmuMode.BOTTOM, requireNotNull(DanmuParser.parseOne("1,4,1,16777215", "a")).mode)
        assertEquals(DanmuMode.TOP, requireNotNull(DanmuParser.parseOne("1,5,1,16777215", "a")).mode)
        assertEquals(DanmuMode.SCROLL_LR, requireNotNull(DanmuParser.parseOne("1,6,1,16777215", "a")).mode)
    }

    @Test
    fun sizeFactorIsRelativeToBiliBaseSize() {
        assertEquals(0.72f, requireNotNull(DanmuParser.parseOne("1,1,18,16777215", "a")).sizeFactor, 0.0001f)
        assertEquals(1f, requireNotNull(DanmuParser.parseOne("1,1,25,16777215", "a")).sizeFactor, 0.0001f)
        assertEquals(1.44f, requireNotNull(DanmuParser.parseOne("1,1,36,16777215", "a")).sizeFactor, 0.0001f)
    }

    @Test
    fun sizeFactorIsClamped() {
        assertEquals(0.6f, requireNotNull(DanmuParser.parseOne("1,1,1,16777215", "a")).sizeFactor, 0.0001f)
        assertEquals(1.6f, requireNotNull(DanmuParser.parseOne("1,1,100,16777215", "a")).sizeFactor, 0.0001f)
    }

    @Test
    fun emptyTextAndNegativeTimeAreDropped() {
        assertNull(DanmuParser.parseOne("1,1,1,16777215", ""))
        assertNull(DanmuParser.parseOne("-1,1,1,16777215", "hello"))
    }

    @Test
    fun xmlEntitiesAreDecoded() {
        val item = requireNotNull(DanmuParser.parseOne("1,1,1,16777215", "a&amp;b&lt;c&gt;d&quot;e&apos;f"))
        assertEquals("a&b<c>d\"e'f", item.text)
    }

    @Test
    fun parseXmlSortsAndDedupes() {
        val xml = "<i>" +
            "<d p=\"2,1,1,16777215\">b</d>" +
            "<d p=\"1,1,1,16777215\">a</d>" +
            "<d p=\"1,1,1,16777215\">a</d>" +
            "</i>"
        val items = DanmuParser.parseXml(xml)
        assertEquals(2, items.size)
        assertEquals(1_000L, items[0].timeMs)
        assertEquals("a", items[0].text)
        assertEquals(2_000L, items[1].timeMs)
        assertEquals("b", items[1].text)
    }

    @Test
    fun parseXmlIgnoresNullAndEmpty() {
        assertTrue(DanmuParser.parseXml(null).isEmpty())
        assertTrue(DanmuParser.parseXml("").isEmpty())
        assertTrue(DanmuParser.parseXml("<i></i>").isEmpty())
    }

    @Test
    fun specialUsesJsonContentAsText() {
        val json = "[\"0.5\",\"0.5\",\"1-0\",\"5\",\"hi\",\"0\",\"0\"]"
        val item = requireNotNull(DanmuParser.parseOne("1,7,1,16777215", json))
        assertEquals(DanmuMode.SPECIAL, item.mode)
        assertEquals("hi", item.text)
        val motion = requireNotNull(item.special)
        assertEquals(341f, motion.beginX, 0.01f)
        assertEquals(219f, motion.beginY, 0.01f)
        assertEquals(341f, motion.endX, 0.01f)
        assertEquals(219f, motion.endY, 0.01f)
        assertEquals(1f, motion.beginAlpha, 0.0001f)
        assertEquals(0f, motion.endAlpha, 0.0001f)
        assertEquals(5_000L, motion.durationMs)
        assertEquals(5_000L, motion.translationDurationMs)
        assertEquals(0L, motion.translationDelayMs)
        assertEquals(0f, motion.rotateZ, 0.0001f)
        assertEquals(0f, motion.rotateY, 0.0001f)
        assertTrue(!motion.quadraticEaseOut)
        assertNull(motion.path)
    }

    @Test
    fun specialParsesTranslationRotationAndPath() {
        val json = "[\"0.5\",\"0.5\",\"1-0.2\",\"4\",\"hi\",\"15\",\"-30\"," +
            "\"0.8\",\"0.2\",\"3000\",\"500\",\"true\",\"0\",\"0\",\"M1,2 L3,4\"]"
        val motion = requireNotNull(requireNotNull(DanmuParser.parseOne("1,7,1,16777215", json)).special)
        assertEquals(545.6f, motion.endX, 0.01f)
        assertEquals(87.6f, motion.endY, 0.01f)
        assertEquals(4_000L, motion.durationMs)
        assertEquals(3_000L, motion.translationDurationMs)
        assertEquals(500L, motion.translationDelayMs)
        assertEquals(15f, motion.rotateZ, 0.0001f)
        assertEquals(-30f, motion.rotateY, 0.0001f)
        assertEquals(0.2f, motion.endAlpha, 0.0001f)
        assertTrue(motion.quadraticEaseOut)
        val path = requireNotNull(motion.path)
        assertEquals(2, path.size)
        assertEquals(1f, path[0].first, 0.0001f)
        assertEquals(2f, path[0].second, 0.0001f)
        assertEquals(3f, path[1].first, 0.0001f)
        assertEquals(4f, path[1].second, 0.0001f)
    }

    @Test
    fun absoluteCoordinatesAreNotScaled() {
        val json = "[\"100\",\"50\",\"1\",\"2\",\"hi\",\"0\",\"0\",\"200\",\"60\",\"500\",\"0\"]"
        val motion = requireNotNull(requireNotNull(DanmuParser.parseOne("1,7,1,16777215", json)).special)
        assertEquals(100f, motion.beginX, 0.0001f)
        assertEquals(50f, motion.beginY, 0.0001f)
        assertEquals(200f, motion.endX, 0.0001f)
        assertEquals(60f, motion.endY, 0.0001f)
    }

    @Test
    fun invalidSpecialIsDropped() {
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "not-json"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\"]"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",\"0.5\",\"1\",\"2\"]"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",\"0.5\",\"1\",\"2\",\"\"]"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"x\",\"0.5\",\"1\",\"2\",\"hi\"]"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",\"0.5\",\"1-x\",\"2\",\"hi\"]"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",\"0.5\",\"1\",\"2\",\"hi\",\"x\",\"0\"]"))
    }

    @Test
    fun numericSpecialFieldsAreCoerced() {
        val json = "[0.5,0.5,1,2,\"hi\",0,0]"
        val item = requireNotNull(DanmuParser.parseOne("1,7,1,16777215", json))
        assertEquals("hi", item.text)
        val motion = requireNotNull(item.special)
        assertEquals(341f, motion.beginX, 0.01f)
        assertEquals(219f, motion.beginY, 0.01f)
        assertEquals(1f, motion.beginAlpha, 0.0001f)
        assertEquals(2_000L, motion.durationMs)
    }

    @Test
    fun malformedJsonArrayIsDropped() {
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",,"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\" \"0.5\"]"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",\"0.5\",\"1\",\"2\",\"hi\"]trailing"))
        assertNull(DanmuParser.parseOne("1,7,1,16777215", "[\"0.5\",\"0.5\",\"1\",\"2\",\"hi\",]"))
    }
}
