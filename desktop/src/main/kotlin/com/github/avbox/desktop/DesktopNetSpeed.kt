package com.github.avbox.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference

internal object DesktopNetSpeed {

    private interface IpHlpApi : Library {
        fun GetIfTable2(table: PointerByReference): Int
        fun FreeMibTable(table: Pointer)
    }

    private val api: IpHlpApi? = runCatching {
        Native.load("iphlpapi", IpHlpApi::class.java)
    }.getOrNull()

    private var lastTotal = -1L

    private var lastAt = 0L

    fun sample(): Long {
        val total = readTotalBytes() ?: return 0L
        val now = System.currentTimeMillis()
        val previousTotal = lastTotal
        val previousAt = lastAt
        lastTotal = total
        lastAt = now
        if (previousTotal < 0 || previousAt <= 0) return 0L
        val elapsed = now - previousAt
        if (elapsed <= 0) return 0L
        val delta = total - previousTotal
        if (delta <= 0) return 0L
        if (delta > MAX_BYTES_PER_MS * elapsed) return 0L
        return delta * 1000L / elapsed
    }

    internal fun readTotalBytes(): Long? {
        val library = api ?: return null
        val tableRef = PointerByReference()
        if (library.GetIfTable2(tableRef) != 0) return null
        val table = tableRef.value ?: return null
        try {
            val count = table.getInt(0L)
            if (count <= 0) return null
            var total = 0L
            for (index in 0 until count) {
                val base = TABLE_HEADER_BYTES + index.toLong() * ROW_BYTES
                val flags = table.getByte(base + FLAGS_OFFSET).toInt()
                if ((flags and HARDWARE_INTERFACE_BIT) == 0) continue
                total += table.getLong(base + IN_OCTETS_OFFSET)
            }
            return total
        } finally {
            runCatching { library.FreeMibTable(table) }
        }
    }

    private const val TABLE_HEADER_BYTES = 8L

    private const val ROW_BYTES = 1352L

    private const val FLAGS_OFFSET = 1152L

    private const val IN_OCTETS_OFFSET = 1208L

    private const val HARDWARE_INTERFACE_BIT = 1

    private const val MAX_BYTES_PER_MS = 10_000_000L
}
