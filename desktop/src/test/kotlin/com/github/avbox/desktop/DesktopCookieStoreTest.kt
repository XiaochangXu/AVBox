package com.github.avbox.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

import java.io.File

class DesktopCookieStoreTest {

    @Test
    fun keepsCookieAcrossStoreRecreation() {
        val root = File(System.getProperty("java.io.tmpdir"), "avbox-cookie-" + System.nanoTime())
        DesktopPlatformEnv.install(root)
        try {
            val first = DesktopCookieStore()
            assertTrue("set 失败", first.set("https://example.com/a", "sid=abc"))
            val reopened = DesktopCookieStore()
            assertEquals("sid=abc", reopened.get("https://example.com/a"))
            assertEquals("", reopened.get("https://other.com/a"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun mergesMultipleCookies() {
        val root = File(System.getProperty("java.io.tmpdir"), "avbox-cookie-" + System.nanoTime())
        DesktopPlatformEnv.install(root)
        try {
            val store = DesktopCookieStore()
            store.set("https://example.com/", "a=1")
            store.set("https://example.com/", "b=2")
            val text = store.get("https://example.com/x")
            assertTrue("缺少 a=1: $text", text.contains("a=1"))
            assertTrue("缺少 b=2: $text", text.contains("b=2"))
        } finally {
            root.deleteRecursively()
        }
    }
}
