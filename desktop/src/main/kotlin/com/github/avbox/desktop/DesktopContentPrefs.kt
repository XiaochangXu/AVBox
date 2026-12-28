package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import org.json.JSONObject

internal object DesktopContentPrefs {

    private const val TAG = "DesktopContentPrefs"

    private const val FIELD_DECODE = "exo"

    private const val FIELD_SPEED = "sp"

    private const val FIELD_SCALE = "sc"

    private val lock = Any()

    fun key(sourceKey: String?, vodId: String?): String? {
        val source = sourceKey.orEmpty()
        val id = vodId.orEmpty()
        if (source.isEmpty() || id.isEmpty()) return null
        return source + "|" + id
    }

    fun decode(key: String?): Boolean? {
        val node = node(key) ?: return null
        return if (node.has(FIELD_DECODE)) node.optBoolean(FIELD_DECODE) else null
    }

    fun speed(key: String?): Float? {
        val node = node(key) ?: return null
        if (!node.has(FIELD_SPEED)) return null
        val value = node.optDouble(FIELD_SPEED, Double.NaN)
        return if (value.isFinite() && value > 0.0) value.toFloat() else null
    }

    fun setDecode(key: String?, hardware: Boolean) {
        write(key) { it.put(FIELD_DECODE, hardware) }
    }

    fun setSpeed(key: String?, speed: Float) {
        if (!speed.isFinite() || speed <= 0f) return
        write(key) { it.put(FIELD_SPEED, speed.toDouble()) }
    }

    fun scale(key: String?): DesktopVideoScale? {
        val node = node(key) ?: return null
        if (!node.has(FIELD_SCALE)) return null
        return DesktopVideoScale.parse(node.optString(FIELD_SCALE))
    }

    fun setScale(key: String?, scale: DesktopVideoScale) {
        write(key) { it.put(FIELD_SCALE, scale.stored) }
    }

    fun hasDecode(key: String?): Boolean = node(key)?.has(FIELD_DECODE) == true

    fun hasScale(key: String?): Boolean = node(key)?.has(FIELD_SCALE) == true

    fun clear(key: String?) {
        val name = key?.takeIf { it.isNotEmpty() } ?: return
        synchronized(lock) {
            runCatching {
                val root = load()
                if (root.has(name)) {
                    root.remove(name)
                    save(root)
                }
            }.onFailure { AppLog.e(TAG, it) }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            runCatching { save(JSONObject()) }.onFailure { AppLog.e(TAG, it) }
        }
    }

    fun clearAll(keys: Collection<String>) {
        if (keys.isEmpty()) return
        synchronized(lock) {
            runCatching {
                val root = load()
                var changed = false
                for (key in keys) {
                    if (key.isNotEmpty() && root.has(key)) {
                        root.remove(key)
                        changed = true
                    }
                }
                if (changed) save(root)
            }.onFailure { AppLog.e(TAG, it) }
        }
    }

    fun globalDecode(): Boolean = runCatching {
        KV.get(KVKeys.DESKTOP_HWDEC, true)
    }.getOrDefault(true)

    private fun node(key: String?): JSONObject? {
        val name = key?.takeIf { it.isNotEmpty() } ?: return null
        return runCatching { load().optJSONObject(name) }.getOrNull()
    }

    private fun write(key: String?, block: (JSONObject) -> Unit) {
        val name = key?.takeIf { it.isNotEmpty() } ?: return
        synchronized(lock) {
            runCatching {
                val root = load()
                val node = root.optJSONObject(name) ?: JSONObject()
                block(node)
                root.put(name, node)
                save(root)
            }.onFailure { AppLog.e(TAG, it) }
        }
    }

    private fun load(): JSONObject = runCatching {
        JSONObject(KV.get(KVKeys.DESKTOP_CONTENT_PREFS, ""))
    }.getOrDefault(JSONObject())

    private fun save(root: JSONObject) {
        KV.put(KVKeys.DESKTOP_CONTENT_PREFS, root.toString())
    }
}
