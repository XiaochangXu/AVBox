package com.github.avbox.osc.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

internal fun Context.findActivityOrNull(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
