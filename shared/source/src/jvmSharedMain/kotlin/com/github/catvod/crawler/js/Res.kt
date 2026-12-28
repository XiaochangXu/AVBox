package com.github.catvod.crawler.js


import com.github.avbox.osc.sourcedata.decodeBase64

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

import java.io.ByteArrayInputStream
import java.nio.charset.Charset
import java.util.Arrays

class Res {

    @field:SerializedName("code")
    private var code: Int? = null

    @field:SerializedName("buffer")
    private var buffer: Int? = null

    @field:SerializedName("content")
    private var content: String? = null

    @field:SerializedName("headers")
    private var headers: JsonElement? = null

    fun getCode(): Int {
        return code ?: 200
    }

    fun getBuffer(): Int {
        return buffer ?: 0
    }

    fun getContent(): String {
        val value = content
        return if (value.isNullOrEmpty()) "" else value
    }

    private fun getHeaders(): JsonElement? {
        return headers
    }

    fun getHeader(): Map<String, String> {
        return Json.toMap(getHeaders())
    }

    fun getContentType(): String {
        val header = getHeader()
        val keys = Arrays.asList("Content-Type", "content-type")
        for (key in keys) header[key]?.let { return it }
        return "application/octet-stream"
    }

    fun getStream(): ByteArrayInputStream {
        if (getBuffer() == 2) return ByteArrayInputStream(decodeBase64(getContent()))
        return ByteArrayInputStream(getContent().toByteArray(Charset.defaultCharset()))
    }

    companion object {

        @JvmStatic
        fun objectFrom(json: String): Res {
            return Gson().fromJson(json, Res::class.java)
        }
    }
}
