package com.github.catvod.crawler.js.rsa

import com.github.avbox.osc.sourcedata.decodeBase64
import com.github.avbox.osc.sourcedata.encodeBase64

import java.nio.ByteBuffer
import java.nio.charset.Charset

class DataUtils {

    companion object {

        @JvmStatic
        fun base64Decode(data: String?): ByteArray {
            return decodeBase64(requireNotNull(data) { "base64 data is null" }.toByteArray(Charset.defaultCharset()))
        }

        @JvmStatic
        fun base64Encode(data: ByteArray): String {
            return encodeBase64(data)
        }

        @JvmStatic
        fun byte2Int(bytes: ByteArray): Int {
            val buffer = ByteBuffer.wrap(bytes)
            return buffer.getInt()
        }

        @JvmStatic
        fun int2byte(data: Int): ByteArray {
            val buffer = ByteBuffer.allocate(4)
            buffer.putInt(data)
            return buffer.array()
        }
    }
}
