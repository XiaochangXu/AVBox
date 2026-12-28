package com.github.avbox.osc.util

import org.junit.Assert.assertEquals
import org.junit.Test

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class AesCipherTest {

    private val key = "0123456789abcdef"
    private val iv = "abcdef0123456789"
    private val plain = "{\"sites\":[]}"

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    private fun aesKey(): SecretKeySpec = SecretKeySpec(key.toByteArray(), "AES")

    @Test
    fun cbcDecryptsRoundTrip() {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey(), IvParameterSpec(iv.toByteArray()))
        val hex = toHex(cipher.doFinal(plain.toByteArray()))
        assertEquals(plain, AES.CBC(hex, key, iv))
    }

    @Test
    fun ecbDecryptsRoundTrip() {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey())
        val hex = toHex(cipher.doFinal(plain.toByteArray()))
        assertEquals(plain, AES.ECB(hex, key))
    }
}
