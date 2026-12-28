package com.github.avbox.osc.ui.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.github.avbox.osc.util.AppLog

actual object PlatformNavigator {

    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext ?: context
    }

    actual fun openUrl(url: String): Boolean {
        val context = appContext ?: return false
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            AppLog.e("echo-nav: openUrl failed " + url + " " + e.message)
            false
        }
    }
}
