package com.github.avbox.osc.ui

import android.app.Activity
import android.view.inputmethod.InputMethodManager

internal fun hideIme(activity: Activity?) {
    if (activity == null) return
    val view = activity.window?.currentFocus ?: return
    val imm = activity.getSystemService(InputMethodManager::class.java)
    imm?.hideSoftInputFromWindow(view.windowToken, 0)
}
