package com.github.avbox.desktop

import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

internal enum class DesktopLogLevel { NONE, ERROR, DEBUG }

internal object DesktopLog {

    private const val DEBUG_PROPERTY = "avbox.desktop.debug"

    private const val TRACE_PROPERTY = "avbox.desktop.trace"

    @Volatile
    var level: DesktopLogLevel = DesktopLogLevel.NONE
        private set

    fun load() {
        val stored = runCatching { KV.get(KVKeys.DESKTOP_LOG_LEVEL, 0) }.getOrDefault(0)
        level = DesktopLogLevel.entries.getOrElse(stored) { DesktopLogLevel.NONE }
    }

    fun apply(value: DesktopLogLevel) {
        level = value
        KV.put(KVKeys.DESKTOP_LOG_LEVEL, value.ordinal)
    }

    fun errorEnabled(): Boolean = propertyEnabled(DEBUG_PROPERTY) || level >= DesktopLogLevel.ERROR

    fun infoEnabled(): Boolean = propertyEnabled(DEBUG_PROPERTY) || level >= DesktopLogLevel.DEBUG

    fun traceEnabled(): Boolean = propertyEnabled(TRACE_PROPERTY) || level >= DesktopLogLevel.DEBUG

    private fun propertyEnabled(name: String): Boolean =
        System.getProperty(name)?.toBooleanStrictOrNull() == true
}
