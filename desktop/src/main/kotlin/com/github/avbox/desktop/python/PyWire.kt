package com.github.avbox.desktop.python

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

object PyWire {

    const val B64_KEY = "\$b64"

    fun encodeLine(payload: Map<String, Any?>): String {
        val json = JSONObject()
        for ((key, value) in payload) {
            json.put(key, toWire(value))
        }
        return json.toString()
    }

    fun decodeLine(line: String): Map<String, Any?> {
        val json = JSONObject(line)
        val decoded = LinkedHashMap<String, Any?>()
        for (key in json.keys()) {
            decoded[key] = fromWire(json.opt(key))
        }
        return decoded
    }

    fun toWire(value: Any?): Any? {
        return when (value) {
            null -> JSONObject.NULL
            is ByteArray -> JSONObject().put(B64_KEY, Base64.getEncoder().encodeToString(value))
            is Map<*, *> -> {
                val json = JSONObject()
                for ((key, item) in value) {
                    json.put(key.toString(), toWire(item))
                }
                json
            }
            is Iterable<*> -> {
                val array = JSONArray()
                for (item in value) {
                    array.put(toWire(item))
                }
                array
            }
            is Array<*> -> {
                val array = JSONArray()
                for (item in value) {
                    array.put(toWire(item))
                }
                array
            }
            else -> value
        }
    }

    fun fromWire(value: Any?): Any? {
        return when (value) {
            null -> null
            JSONObject.NULL -> null
            is JSONObject -> {
                if (value.length() == 1 && value.has(B64_KEY)) {
                    val encoded = value.opt(B64_KEY)
                    if (encoded is String) return Base64.getDecoder().decode(encoded)
                }
                val decoded = LinkedHashMap<String, Any?>()
                for (key in value.keys()) {
                    decoded[key] = fromWire(value.opt(key))
                }
                decoded
            }
            is JSONArray -> {
                val list = ArrayList<Any?>(value.length())
                for (index in 0 until value.length()) {
                    list.add(fromWire(value.opt(index)))
                }
                list
            }
            else -> value
        }
    }
}
