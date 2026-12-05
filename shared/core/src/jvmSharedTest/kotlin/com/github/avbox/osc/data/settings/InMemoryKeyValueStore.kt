package com.github.avbox.osc.data.settings

import com.github.avbox.shared.core.KeyValueStore

internal class InMemoryKeyValueStore : KeyValueStore {

    private val values = LinkedHashMap<String, String>()

    val writes = ArrayList<String>()

    val removals = ArrayList<String>()

    override fun encode(key: String, value: String): Boolean {
        values[key] = value
        writes += key
        return true
    }

    override fun decodeString(key: String): String? = values[key]

    override fun containsKey(key: String): Boolean = values.containsKey(key)

    override fun removeValueForKey(key: String) {
        values.remove(key)
        removals += key
    }

    override fun allKeys(): Array<String>? = values.keys.toTypedArray()
}
