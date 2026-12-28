package com.github.avbox.osc.sourcedata

import java.util.Base64

internal fun decodeBase64Url(text: String): ByteArray {
    val padding = (4 - text.length % 4) % 4
    return Base64.getUrlDecoder().decode(text + "=".repeat(padding))
}

internal fun decodeBase64(text: String): ByteArray =
    Base64.getMimeDecoder().decode(text)

internal fun decodeBase64(bytes: ByteArray): ByteArray =
    Base64.getMimeDecoder().decode(bytes)

internal fun encodeBase64(bytes: ByteArray): String =
    Base64.getEncoder().encodeToString(bytes)
