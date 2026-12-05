package com.github.avbox.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.rememberWindowState
import com.github.avbox.osc.util.KV
import java.awt.GraphicsEnvironment
import java.awt.Rectangle

data class WindowGeometry(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
)

data class RestoredWindow(
    val geometry: WindowGeometry,
    val maximized: Boolean,
)

object DesktopWindowGeometry {

    private const val KEY_X = "desktop_window_x"

    private const val KEY_Y = "desktop_window_y"

    private const val KEY_WIDTH = "desktop_window_width"

    private const val KEY_HEIGHT = "desktop_window_height"

    private const val KEY_MAXIMIZED = "desktop_window_maximized"

    private const val DEFAULT_WIDTH = 1230

    private const val DEFAULT_HEIGHT = 780

    private const val MIN_WIDTH = 960

    private const val MIN_HEIGHT = 540

    private const val VISIBLE_PROBE = 120

    fun load(density: Float): RestoredWindow {
        val width = KV.get(KEY_WIDTH, DEFAULT_WIDTH).coerceAtLeast(MIN_WIDTH)
        val height = KV.get(KEY_HEIGHT, DEFAULT_HEIGHT).coerceAtLeast(MIN_HEIGHT)
        val x = KV.get(KEY_X, Int.MIN_VALUE)
        val y = KV.get(KEY_Y, Int.MIN_VALUE)
        val maximized = KV.get(KEY_MAXIMIZED, false)
        if (x == Int.MIN_VALUE || y == Int.MIN_VALUE) {
            return RestoredWindow(centered(width, height, density), maximized)
        }
        val saved = WindowGeometry(x, y, width, height)
        val geometry = if (onScreen(saved, density)) saved else centered(width, height, density)
        return RestoredWindow(geometry, maximized)
    }

    fun save(geometry: WindowGeometry, maximized: Boolean) {
        KV.put(KEY_X, geometry.x)
        KV.put(KEY_Y, geometry.y)
        KV.put(KEY_WIDTH, geometry.width)
        KV.put(KEY_HEIGHT, geometry.height)
        KV.put(KEY_MAXIMIZED, maximized)
    }

    private fun onScreen(geometry: WindowGeometry, density: Float): Boolean {
        val probe = Rectangle(
            geometry.x,
            geometry.y,
            minOf(geometry.width, VISIBLE_PROBE),
            minOf(geometry.height, VISIBLE_PROBE),
        )
        return screens(density).any { it.contains(probe) }
    }

    private fun centered(width: Int, height: Int, density: Float): WindowGeometry {
        val primary = screens(density).firstOrNull() ?: Rectangle(0, 0, DEFAULT_WIDTH, DEFAULT_HEIGHT)
        return WindowGeometry(
            x = primary.x + (primary.width - width) / 2,
            y = primary.y + (primary.height - height) / 2,
            width = width,
            height = height,
        )
    }

    private fun screens(density: Float): List<Rectangle> {
        val scale = if (density <= 0f) 1f else density
        val devices = try {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
        } catch (th: Throwable) {
            return emptyList()
        }
        return devices.map { device ->
            val bounds = device.defaultConfiguration.bounds
            Rectangle(
                (bounds.x / scale).toInt(),
                (bounds.y / scale).toInt(),
                (bounds.width / scale).toInt(),
                (bounds.height / scale).toInt(),
            )
        }
    }
}

@Composable
fun rememberRestoredWindowState(): Pair<WindowState, WindowGeometry> {
    val density = LocalDensity.current.density
    val restored = remember { DesktopWindowGeometry.load(density) }
    val state = rememberWindowState(
        placement = if (restored.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
        position = WindowPosition(restored.geometry.x.dp, restored.geometry.y.dp),
        size = DpSize(restored.geometry.width.dp, restored.geometry.height.dp),
    )
    return state to restored.geometry
}
