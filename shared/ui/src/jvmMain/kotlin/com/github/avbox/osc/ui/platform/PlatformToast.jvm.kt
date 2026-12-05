package com.github.avbox.osc.ui.platform

actual object PlatformToast {

    private const val MAX_PENDING = 32
    private val pending = ArrayDeque<String>()

    actual fun show(message: CharSequence) {
        show(message, false)
    }

    actual fun show(message: CharSequence, long: Boolean) {
        synchronized(pending) {
            if (pending.size == MAX_PENDING) pending.removeFirst()
            pending.addLast(message.toString())
        }
    }

    fun drain(): List<String> = synchronized(pending) {
        val messages = pending.toList()
        pending.clear()
        messages
    }
}
