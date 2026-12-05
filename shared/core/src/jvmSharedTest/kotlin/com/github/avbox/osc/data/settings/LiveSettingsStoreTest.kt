package com.github.avbox.osc.data.settings

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.google.gson.JsonArray
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LiveSettingsStoreTest {

    private lateinit var storage: InMemoryKeyValueStore

    @Before
    fun setUp() {
        storage = InMemoryKeyValueStore()
        KV.install(storage)
        LiveSettingsStore.reloadForTest()
    }

    @Test
    fun defaultsComeFromEmptyStorage() {
        val current = LiveSettingsStore.current
        assertEquals(1, current.connectTimeoutIndex)
        assertFalse(current.showTime)
        assertFalse(current.showNetSpeed)
        assertFalse(current.channelReverse)
        assertFalse(current.crossGroup)
        assertEquals(0, current.groupList.size())
    }

    @Test
    fun settersPersistAndPublishSnapshot() {
        LiveSettingsStore.setConnectTimeoutIndex(4)
        LiveSettingsStore.setShowTime(true)
        LiveSettingsStore.setShowNetSpeed(true)
        LiveSettingsStore.setChannelReverse(true)
        LiveSettingsStore.setCrossGroup(true)

        assertEquals(4, KV.get(KVKeys.LIVE_CONNECT_TIMEOUT, 1))
        assertTrue(KV.get(KVKeys.LIVE_SHOW_TIME, false))
        assertTrue(KV.get(KVKeys.LIVE_SHOW_NET_SPEED, false))
        assertTrue(KV.get(KVKeys.LIVE_CHANNEL_REVERSE, false))
        assertTrue(KV.get(KVKeys.LIVE_CROSS_GROUP, false))

        val current = LiveSettingsStore.current
        assertEquals(4, current.connectTimeoutIndex)
        assertTrue(current.showTime)
        assertTrue(current.showNetSpeed)
        assertTrue(current.channelReverse)
        assertTrue(current.crossGroup)
    }

    @Test
    fun eachSetterWritesOnlyItsOwnKey() {
        LiveSettingsStore.setShowTime(true)
        assertEquals(listOf(KVKeys.LIVE_SHOW_TIME), storage.writes)
        storage.writes.clear()

        LiveSettingsStore.setCrossGroup(true)
        assertEquals(listOf(KVKeys.LIVE_CROSS_GROUP), storage.writes)
    }

    @Test
    fun replaceGroupListPersistsAndPublishes() {
        val groups = JsonParser.parseString("[{\"group\":\"央视\"},{\"group\":\"卫视\"}]").asJsonArray
        LiveSettingsStore.replaceGroupList(groups)

        val stored = KV.get(KVKeys.LIVE_GROUP_LIST, JsonArray())
        assertEquals(2, stored.size())
        assertEquals("央视", stored.get(0).asJsonObject.get("group").asString)
        assertEquals(2, LiveSettingsStore.current.groupList.size())
    }

    @Test
    fun groupListRoundTripsThroughStorage() {
        val groups = JsonParser.parseString("[{\"group\":\"央视\"}]").asJsonArray
        LiveSettingsStore.replaceGroupList(groups)
        LiveSettingsStore.reloadForTest()

        val reloaded = LiveSettingsStore.current.groupList
        assertEquals(1, reloaded.size())
        assertEquals("央视", reloaded.get(0).asJsonObject.get("group").asString)
    }

}
