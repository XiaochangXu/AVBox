package com.github.avbox.shared.core

interface Logger {
    val debug: Boolean

    fun i(msg: String?)

    fun d(msg: String?)

    fun d(tag: String?, msg: String?)

    fun e(msg: String?)

    fun e(msg: String?, tr: Throwable?)

    fun e(tag: String?, msg: String?, tr: Throwable?)
}
