package com.github.avbox.osc.ui.theme

import android.content.Context
import android.os.Build
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.toArgb
import com.github.avbox.osc.util.ThemeSource

fun ThemeConfig.windowSurfaceArgb(context: Context): Int {
    val dark = isDark(SystemDarkState.isDark)
    val scheme = when {
        source == ThemeSource.CUSTOM -> customScheme(seedArgb, dark, style)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    val resolved = if (dark && pureBlack) scheme.toPureBlack() else scheme
    return resolved.surface.toArgb()
}
