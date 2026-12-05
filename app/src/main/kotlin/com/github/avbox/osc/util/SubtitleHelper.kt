package com.github.avbox.osc.util

import android.app.Activity

object SubtitleHelper {

    @JvmStatic
    fun subtitleTextAutoSize(activity: Activity?): Int {
        val screenSqrt = ScreenUtils.getSqrt(activity ?: return 16)
        var subtitleTextSize = 16
        if (screenSqrt > 7.0 && screenSqrt <= 13.0) {
            subtitleTextSize = 24
        } else if (screenSqrt > 13.0 && screenSqrt <= 50.0) {
            subtitleTextSize = 36
        } else if (screenSqrt > 50.0) {
            subtitleTextSize = 46
        }
        return subtitleTextSize
    }
}
