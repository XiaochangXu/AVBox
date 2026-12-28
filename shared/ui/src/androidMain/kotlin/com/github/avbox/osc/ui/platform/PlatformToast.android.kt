package com.github.avbox.osc.ui.platform

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast

actual object PlatformToast {

    private var appContext: Context? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun install(context: Context) {
        appContext = context.applicationContext ?: context
    }

    actual fun show(message: CharSequence) {
        show(message, false)
    }

    actual fun show(message: CharSequence, long: Boolean) {
        val context = appContext ?: return
        val duration = if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(context, message, duration).show()
        } else {
            mainHandler.post { Toast.makeText(context, message, duration).show() }
        }
    }
}
