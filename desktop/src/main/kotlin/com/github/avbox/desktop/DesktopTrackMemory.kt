package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import java.util.Locale

internal object DesktopTrackMemory {

    private const val TAG = "DesktopTrackMemory"

    const val AUDIO = "audio"
    const val VIDEO = "video"

    private const val KEY_PREFIX = "track_mem_"
    private const val CONTENT_SEP = "@"

    fun contentKey(sourceKey: String?, vodId: String?): String {
        val source = trim(sourceKey)
        val id = trim(vodId)
        if (source.isEmpty() || id.isEmpty()) return ""
        return source + CONTENT_SEP + id
    }

    fun audioFingerprint(language: String?, codec: String?, channels: Int): String {
        return "A" + "/" + field(language) + "/" + fieldCodec(codec) + "/" + (if (channels > 0) channels.toString() else "")
    }

    fun videoFingerprint(codec: String?, width: Int, height: Int): String {
        val size = if (width > 0 && height > 0) width.toString() + "x" + height else ""
        return "V" + "/" + fieldCodec(codec) + "/" + size
    }

    fun usable(fingerprint: String?): Boolean {
        if (fingerprint == null) return false
        val parts = fingerprint.split("/")
        if (parts.size < 2) return false
        for (index in 1 until parts.size) {
            if (parts[index].isNotEmpty()) return true
        }
        return false
    }

    fun pick(available: List<String>?, remembered: String?): Int {
        if (available == null || available.isEmpty() || !usable(remembered)) return -1
        for (index in available.indices) {
            if (remembered == available[index]) return index
        }
        val language = fieldAt(remembered, 1)
        if (language.isEmpty()) return -1
        var matched = -1
        for (index in available.indices) {
            if (language != fieldAt(available[index], 1)) continue
            if (matched >= 0) return -1
            matched = index
        }
        return matched
    }

    fun save(contentKey: String?, slot: String, fingerprint: String?) {
        if (!isValidSlot(slot)) return
        if (contentKey.isNullOrEmpty() || !usable(fingerprint)) return
        KV.put(slotKey(contentKey, slot), fingerprint)
        AppLog.i("echo-track-memory save " + slot + "=" + fingerprint)
    }

    fun load(contentKey: String?, slot: String): String? {
        if (!isValidSlot(slot) || contentKey.isNullOrEmpty()) return null
        val value = runCatching { KV.get(slotKey(contentKey, slot), "") }.getOrDefault("")
        return if (usable(value)) value else null
    }

    fun delete(contentKey: String?) {
        if (contentKey.isNullOrEmpty()) return
        runCatching {
            KV.delete(slotKey(contentKey, AUDIO))
            KV.delete(slotKey(contentKey, VIDEO))
        }.onFailure { AppLog.e(TAG, it) }
    }

    fun deleteAll() {
        runCatching {
            for (key in KV.keys(KEY_PREFIX)) {
                KV.delete(key)
            }
        }.onFailure { AppLog.e(TAG, it) }
    }

    private fun isValidSlot(slot: String): Boolean = slot == AUDIO || slot == VIDEO

    private fun slotKey(contentKey: String, slot: String): String = KEY_PREFIX + contentKey + "_" + slot

    private fun trim(text: String?): String = text?.trim().orEmpty()

    private fun field(text: String?): String = trim(text).replace("/", " ")

    private fun fieldCodec(codec: String?): String = field(codec).lowercase(Locale.ROOT)

    private fun fieldAt(fingerprint: String?, index: Int): String {
        if (fingerprint == null) return ""
        val parts = fingerprint.split("/")
        return if (index >= 0 && index < parts.size) parts[index] else ""
    }
}
