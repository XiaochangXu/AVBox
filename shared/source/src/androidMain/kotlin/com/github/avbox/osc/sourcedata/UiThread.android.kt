package com.github.avbox.osc.sourcedata

import android.os.Looper

internal actual fun isUiThread(): Boolean = Looper.myLooper() === Looper.getMainLooper()
