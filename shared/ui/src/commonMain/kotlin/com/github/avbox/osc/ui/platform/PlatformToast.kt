package com.github.avbox.osc.ui.platform

expect object PlatformToast {

    fun show(message: CharSequence)

    fun show(message: CharSequence, long: Boolean)
}
