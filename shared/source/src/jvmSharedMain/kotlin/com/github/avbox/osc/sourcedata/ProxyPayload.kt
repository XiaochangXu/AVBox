package com.github.avbox.osc.sourcedata

class ProxyPayload(
    val status: Int,
    val mime: String,
    val body: ByteArray,
    val headers: Map<String, String>? = null,
)
