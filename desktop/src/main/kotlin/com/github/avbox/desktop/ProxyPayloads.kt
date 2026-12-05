package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.ProxyPayload

import java.io.InputStream

internal fun proxyPayloadOf(raw: Array<Any?>?): ProxyPayload? {
    if (raw == null || raw.size < MIN_PAYLOAD_SIZE) return null
    val status = (raw[0] as? Number)?.toInt() ?: 200
    val mime = raw[1]?.toString() ?: DEFAULT_MIME
    return ProxyPayload(status, mime, bodyOf(raw[2]), headersOf(raw.getOrNull(3)))
}

private fun bodyOf(raw: Any?): ByteArray = when (raw) {
    null -> ByteArray(0)
    is InputStream -> raw.readBytes()
    is ByteArray -> raw
    else -> ByteArray(0)
}

private fun headersOf(raw: Any?): Map<String, String>? {
    val source = raw as? Map<*, *> ?: return null
    val result = LinkedHashMap<String, String>()
    for ((name, value) in source) result[name.toString()] = value.toString()
    return result
}

private const val MIN_PAYLOAD_SIZE = 3

private const val DEFAULT_MIME = "application/octet-stream"
