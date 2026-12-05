package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV

internal object DesktopSubtitleMemory {

    private const val TAG = "DesktopSubtitleMemory"

    private const val KEY_PREFIX = "desktop_sub_mem_"
    private const val CONTENT_SEP = "@"
    private const val SLOT_SEP = "|"

    private const val OFF = "#off"
    private const val FILE = "#file:"
    private const val TRACK = "#track:"
    private const val ORDINAL = "#"

    fun contentKey(sourceKey: String?, vodId: String?): String {
        val source = sourceKey?.trim().orEmpty()
        val id = vodId?.trim().orEmpty()
        if (source.isEmpty() || id.isEmpty()) return ""
        return source + CONTENT_SEP + id
    }

    fun offRecord(): String = OFF

    fun fileRecord(path: String): String = if (path.trim().isEmpty()) "" else FILE + path.trim()

    fun trackRecord(lang: String, title: String, ordinal: Int): String {
        val safeLang = slug(lang)
        val safeTitle = slug(title)
        if (safeLang.isEmpty() && safeTitle.isEmpty()) {
            return if (ordinal > 0) TRACK + ORDINAL + ordinal else ""
        }
        return TRACK + safeLang + SLOT_SEP + safeTitle
    }

    fun trackOrdinal(record: String?): Int {
        if (!isTrack(record)) return 0
        val rest = record.orEmpty().substring(TRACK.length)
        if (!rest.startsWith(ORDINAL)) return 0
        return rest.substring(ORDINAL.length).toIntOrNull() ?: 0
    }

    fun save(contentKey: String?, record: String?) {
        if (contentKey.isNullOrEmpty() || record.isNullOrEmpty()) return
        KV.put(storageKey(contentKey), record)
        AppLog.i("echo-desktop-subtitle-memory save key=$contentKey record=$record")
    }

    fun load(contentKey: String?): String? {
        if (contentKey.isNullOrEmpty()) return null
        val value = runCatching { KV.get(storageKey(contentKey), "") }.getOrDefault("")
        return if (value.isEmpty()) null else value
    }

    fun delete(contentKey: String?) {
        if (contentKey.isNullOrEmpty()) return
        runCatching { KV.delete(storageKey(contentKey)) }.onFailure { AppLog.e(TAG, it) }
    }

    fun deleteAll() {
        runCatching {
            for (key in KV.keys(KEY_PREFIX)) {
                KV.delete(key)
            }
        }.onFailure { AppLog.e(TAG, it) }
    }

    fun isOff(record: String?): Boolean = record == OFF

    fun isFile(record: String?): Boolean = record != null && record.startsWith(FILE)

    fun isTrack(record: String?): Boolean = record != null && record.startsWith(TRACK)

    fun filePath(record: String?): String {
        if (!isFile(record)) return ""
        return record.orEmpty().substring(FILE.length)
    }

    fun trackLang(record: String?): String = trackField(record, 0)

    fun trackTitle(record: String?): String = trackField(record, 1)

    private fun trackField(record: String?, index: Int): String {
        if (!isTrack(record)) return ""
        val rest = record.orEmpty().substring(TRACK.length)
        val parts = rest.split(SLOT_SEP)
        return parts.getOrElse(index) { "" }
    }

    private fun slug(value: String): String = value.trim().replace(SLOT_SEP, " ")

    private fun storageKey(contentKey: String): String = KEY_PREFIX + contentKey
}
