package com.github.avbox.osc.ui

import android.graphics.drawable.ColorDrawable
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import com.github.avbox.osc.data.settings.ThemeSettingsStore
import com.github.avbox.osc.ui.settings.toUi
import com.github.avbox.osc.ui.theme.windowSurfaceArgb

internal fun ComponentActivity.enableTransparentEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ),
        navigationBarStyle = SystemBarStyle.light(
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
        ),
    )
    window.setBackgroundDrawable(ColorDrawable(ThemeSettingsStore.current.toUi().windowSurfaceArgb(this)))
}
