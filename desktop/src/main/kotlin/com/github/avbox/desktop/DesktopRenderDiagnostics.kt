package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import org.jetbrains.skiko.SkiaLayer
import org.jetbrains.skiko.SkikoProperties
import java.awt.Component
import java.awt.Container
import java.awt.Window

internal object DesktopRenderDiagnostics {

    private const val TAG = "DesktopRender"

    private var logged = false

    fun logOnce(window: Window) {
        if (logged) return
        logged = true
        runCatching {
            val layer = findLayer(window)
            AppLog.i(
                "echo-desktop-render: actual=" + (layer?.renderApi?.name ?: "unknown") +
                    " requested=" + SkikoProperties.renderApi.name +
                    " vsync=" + SkikoProperties.vsyncEnabled +
                    " windowAlpha=" + (window.background?.alpha ?: 255) +
                    " frameBuffering=" + SkikoProperties.frameBuffering.name,
            )
        }.onFailure { AppLog.e(TAG, it) }
    }

    private fun findLayer(root: Component): SkiaLayer? {
        if (root is SkiaLayer) return root
        val container = root as? Container ?: return null
        for (child in container.components) findLayer(child)?.let { return it }
        return null
    }
}
