package com.github.avbox.desktop.python

import com.github.avbox.osc.util.AppLog

object PyLogLite {

    private const val SEGMENT = 3 * 1024

    fun d(tag: String, message: String?) {
        if (message == null) return
        if (message.isEmpty()) {
            AppLog.d(tag, "")
            return
        }
        var offset = 0
        while (offset < message.length) {
            val end = minOf(offset + SEGMENT, message.length)
            AppLog.d(tag, message.substring(offset, end))
            offset = end
        }
    }

    fun e(tag: String, message: String?, throwable: Throwable? = null) {
        AppLog.e(tag, message, throwable)
    }
}
