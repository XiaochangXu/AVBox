package com.github.avbox.osc.ui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

class PlatformBackDispatcher {

    private val handlers = ArrayList<() -> Unit>()

    fun push(handler: () -> Unit) {
        handlers.add(handler)
    }

    fun remove(handler: () -> Unit) {
        handlers.remove(handler)
    }

    fun dispatch(): Boolean {
        val handler = handlers.lastOrNull() ?: return false
        handler()
        return true
    }
}

val LocalPlatformBackDispatcher = staticCompositionLocalOf<PlatformBackDispatcher?> { null }

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val dispatcher = LocalPlatformBackDispatcher.current ?: return
    val current by rememberUpdatedState(onBack)
    DisposableEffect(dispatcher, enabled) {
        if (!enabled) {
            onDispose { }
        } else {
            val handler: () -> Unit = { current() }
            dispatcher.push(handler)
            onDispose { dispatcher.remove(handler) }
        }
    }
}
