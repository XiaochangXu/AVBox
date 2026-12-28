package com.github.avbox.osc.ui.page

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.shared.core.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class ConfigTestStore : KeyValueStore {
    private val values = LinkedHashMap<String, String>()

    override fun encode(key: String, value: String): Boolean {
        values[key] = value
        return true
    }

    override fun decodeString(key: String): String? = values[key]

    override fun containsKey(key: String): Boolean = values.containsKey(key)

    override fun removeValueForKey(key: String) {
        values.remove(key)
    }

    override fun allKeys(): Array<String>? = values.keys.toTypedArray()
}

class ConfigManageUiTest {

    @Before
    fun setUp() {
        KV.install(ConfigTestStore())
    }

    @Test
    fun badgeTextPrefersNameThenHostThenEmptyText() {
        assertEquals("name", configBadgeText("name", "https://a.example/x", "empty"))
        assertEquals("a.example", configBadgeText("", "https://a.example/x", "empty"))
        assertEquals("raw", configBadgeText("", "raw", "empty"))
        assertEquals("empty", configBadgeText("", "", "empty"))
    }

    @Test
    fun parseSubscribeSplitsOnTabAndSanitizes() {
        assertEquals(SubscribeSource("name", "https://a.example"), parseSubscribe(" name\t https://a.example "))
        assertEquals(SubscribeSource("only", "only"), parseSubscribe(" only "))
    }

    @Test
    fun subscribeInUseMatchesActiveOrLineSource() {
        assertTrue(configSubscribeInUse("https://a", vodMode = true, "https://a", "", false))
        assertFalse(configSubscribeInUse("https://b", vodMode = true, "https://a", "", false))
        assertTrue(configSubscribeInUse("https://a", vodMode = false, "", "https://a", false))
        assertFalse(configSubscribeInUse("https://a", vodMode = false, "", "https://a", true))

        KV.put(KVKeys.API_LINE_LIST, arrayListOf("line\thttps://line"))
        KV.put(KVKeys.API_LINE_SOURCE, "https://source")
        assertTrue(configSubscribeInUse("https://source", vodMode = true, "https://line", "", false))

        KV.put(KVKeys.LIVE_API_LINE_LIST, arrayListOf("live\thttps://live-line"))
        KV.put(KVKeys.LIVE_API_LINE_SOURCE, "https://live-source")
        assertTrue(configSubscribeInUse("https://live-source", vodMode = false, "", "https://live-line", false))
    }

    @Test
    fun orderSubscribesPutsActiveFirstAndKeepsOthersOrder() {
        val items = listOf("a\thttps://a", "b\thttps://b", "c\thttps://c")
        assertEquals(
            listOf("b\thttps://b", "a\thttps://a", "c\thttps://c"),
            configOrderSubscribes(items, vodMode = true, activeUrl = "https://b", liveActiveUrl = "", liveFollow = false),
        )
    }

    @Test
    fun activeSubscribeNameUsesMatchingNameAndFallsBackToHost() {
        assertEquals(
            "b",
            configActiveSubscribeName(listOf("a\thttps://a", "b\thttps://b"), "https://b", "empty"),
        )
        assertEquals(
            "host.example",
            configActiveSubscribeName(emptyList(), "https://host.example/api", "empty"),
        )
        assertEquals(
            "empty",
            configActiveSubscribeName(emptyList(), "", "empty"),
        )
    }

    @Test
    fun canSwitchRepoDependsOnModeAndApiLineState() {
        assertFalse(configCanSwitchRepo(isVod = true, isTmdb = false, "https://a", "", false))
        assertFalse(configCanSwitchRepo(isVod = true, isTmdb = true, "https://a", "", false))
        KV.put(KVKeys.API_LINE_LIST, arrayListOf("line\thttps://line"))
        assertTrue(configCanSwitchRepo(isVod = true, isTmdb = false, "https://line", "", false))
        KV.put(KVKeys.LIVE_API_LINE_LIST, arrayListOf("live\thttps://live"))
        assertTrue(configCanSwitchRepo(isVod = false, isTmdb = false, "", "https://live", true))
        assertFalse(configCanSwitchRepo(isVod = false, isTmdb = false, "", "https://live", false))
    }
}
