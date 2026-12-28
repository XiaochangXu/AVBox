package com.github.avbox.osc.platform

import android.content.Context
import com.github.avbox.osc.ui.platform.PlatformNavigator
import com.github.avbox.osc.ui.platform.PlatformToast

object AndroidPlatformUi {

    @JvmStatic
    fun install(context: Context) {
        PlatformToast.install(context)
        PlatformNavigator.install(context)
    }
}
