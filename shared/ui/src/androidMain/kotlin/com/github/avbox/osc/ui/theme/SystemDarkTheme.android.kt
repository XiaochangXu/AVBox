package com.github.avbox.osc.ui.theme

import android.app.Application
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun isSystemDarkTheme(): Boolean {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        SystemDarkState.observe(context)
        onDispose { }
    }
    return SystemDarkState.isDark
}

object SystemDarkState {

    private var current by mutableStateOf(readSystemDark())
    private var watching = false

    val isDark: Boolean get() = current

    internal fun observe(context: Context) {
        if (watching) return
        val app = context.applicationContext as? Application ?: return
        watching = true
        app.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                current = isNightUiMode(newConfig.uiMode)
            }

            override fun onLowMemory() {}
        })
    }

    fun refresh() {
        current = readSystemDark()
    }
}

internal fun isNightUiMode(uiMode: Int): Boolean =
    uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

private fun readSystemDark(): Boolean = isNightUiMode(Resources.getSystem().configuration.uiMode)
