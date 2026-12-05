package com.github.avbox.desktop

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopJsonCompatTest {

    @Test
    fun getStringCoercesNonStringValues() {
        val json = JSONObject("{\"value\":0,\"flag\":true,\"text\":\"x\"}")
        assertEquals("0", json.getString("value"))
        assertEquals("true", json.getString("flag"))
        assertEquals("x", json.getString("text"))
    }

    @Test
    fun optStringCoercesAndFallsBack() {
        val json = JSONObject("{\"value\":12.5}")
        assertEquals("12.5", json.optString("value"))
        assertEquals("", json.optString("missing"))
    }

    @Test
    fun tokenerAcceptsAndroidLeniency() {
        val json = JSONObject("{'a':1, b:'x'}")
        assertEquals(1, json.getInt("a"))
        assertEquals("x", json.getString("b"))
    }
}
