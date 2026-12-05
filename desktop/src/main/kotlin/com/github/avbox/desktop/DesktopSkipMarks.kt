package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.json.JSONObject

internal object DesktopSkipMarks {

    private const val TAG = "DesktopSkipMarks"

    private const val FIELD_START = "st"

    private const val FIELD_END = "et"

    private val lock = Any()

    private var cachedRaw: String? = null

    private var cachedRoot: JSONObject? = null

    fun startSeconds(progressKey: String?): Int = read(progressKey).first

    fun endSeconds(progressKey: String?): Int = read(progressKey).second

    fun setStart(progressKey: String?, seconds: Int) {
        write(progressKey, FIELD_START, seconds)
    }

    fun setEnd(progressKey: String?, seconds: Int) {
        write(progressKey, FIELD_END, seconds)
    }

    fun reset(progressKey: String?) {
        val key = progressKey?.takeIf { it.isNotEmpty() } ?: return
        runCatching {
            synchronized(lock) {
                val root = loadLocked()
                root.remove(key)
                saveLocked(root)
            }
        }.onFailure { AppLog.e(TAG, it) }
    }

    fun clearOwner(owner: String?) {
        reset(owner)
    }

    fun clearAll() {
        runCatching {
            synchronized(lock) { saveLocked(JSONObject()) }
        }.onFailure { AppLog.e(TAG, it) }
    }

    fun clearOwners(owners: Collection<String?>) {
        val keys = owners.filterNotNull().filter { it.isNotEmpty() }
        if (keys.isEmpty()) return
        runCatching {
            synchronized(lock) {
                val root = loadLocked()
                var changed = false
                for (key in keys) {
                    if (root.has(key)) {
                        root.remove(key)
                        changed = true
                    }
                }
                if (changed) saveLocked(root)
            }
        }.onFailure { AppLog.e(TAG, it) }
    }

    private fun read(progressKey: String?): Pair<Int, Int> {
        val key = progressKey?.takeIf { it.isNotEmpty() } ?: return 0 to 0
        return runCatching {
            synchronized(lock) {
                val marks = loadLocked().optJSONObject(key)
                if (marks == null) 0 to 0 else marks.optInt(FIELD_START, 0) to marks.optInt(FIELD_END, 0)
            }
        }.getOrDefault(0 to 0)
    }

    private fun write(progressKey: String?, field: String, seconds: Int) {
        val key = progressKey?.takeIf { it.isNotEmpty() } ?: return
        runCatching {
            synchronized(lock) {
                val root = loadLocked()
                val marks = root.optJSONObject(key) ?: JSONObject()
                val value = seconds.coerceAtLeast(0)
                if (value > 0) marks.put(field, value) else marks.remove(field)
                if (marks.length() == 0) root.remove(key) else root.put(key, marks)
                saveLocked(root)
            }
        }.onFailure { AppLog.e(TAG, it) }
    }

    private fun loadLocked(): JSONObject {
        val raw = KV.get(KVKeys.DESKTOP_SKIP_MARKS, "")
        val hit = cachedRoot
        if (hit != null && raw == cachedRaw) return hit
        val parsed = runCatching { JSONObject(raw) }.getOrDefault(JSONObject())
        cachedRaw = raw
        cachedRoot = parsed
        return parsed
    }

    private fun saveLocked(root: JSONObject) {
        val raw = root.toString()
        cachedRaw = raw
        cachedRoot = root
        KV.put(KVKeys.DESKTOP_SKIP_MARKS, raw)
    }
}

internal object DesktopSkipRules {

    fun startSeconds(positionMs: Long, durationMs: Long): Int? {
        if (positionMs > durationMs / 2) return null
        return (positionMs / 1000).toInt()
    }

    fun endSeconds(positionMs: Long, durationMs: Long): Int? {
        if (durationMs <= 0 || positionMs < durationMs / 2) return null
        return ((durationMs - positionMs) / 1000).toInt()
    }
}
