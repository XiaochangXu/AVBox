package com.github.avbox.shared.core

interface KeyValueStore {
    fun encode(key: String, value: String): Boolean
    fun decodeString(key: String): String?
    fun containsKey(key: String): Boolean
    fun removeValueForKey(key: String)
    fun allKeys(): Array<String>?
}
