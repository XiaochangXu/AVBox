package com.github.avbox.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.awt.ComposeWindow
import com.github.avbox.osc.ui.components.LocalPlayerSheetStyle
import com.github.avbox.osc.ui.platform.LocalPlatformBackDispatcher
import com.github.avbox.osc.ui.platform.PlatformBackDispatcher
import com.github.avbox.osc.util.AppLog
import java.awt.Frame
import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.KeyEventDispatcher
import java.awt.KeyboardFocusManager
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import javax.swing.SwingUtilities
import kotlin.math.roundToInt

internal class DesktopPipWindow(
    private val ui: DesktopPlayerUi,
    private val actions: Actions,
    private val content: @Composable () -> Unit = {},
) {

    interface Actions {

        fun onPlayPause()

        fun onSeek(positionMs: Long)

        fun onSeekStep(deltaMs: Long)

        fun onVolumeChange(value: Int)

        fun onCycleAudio()

        fun onCycleSubtitle()

        fun onCycleSpeed()

        fun onToggleFullscreen()

        fun onSurfaceSize(width: Int, height: Int)

        fun onClose()

        fun onDismissOverlay(): Boolean = false

        fun wasJustActivated(): Boolean = false
    }

    @Volatile
    private var focusGainedAt = 0L

    private var window: ComposeWindow? = null

    private val videoWindow = DesktopVideoWindow()

    private val backDispatcher = PlatformBackDispatcher()

    private var dispatcher: KeyEventDispatcher? = null

    private var savedBounds: Rectangle? = null

    private var ownerRef: java.awt.Window? = null

    private var ownerListener: ComponentAdapter? = null

    private var overlaySuspended = false

    private var resumeVisible = false

    fun isShowing(): Boolean = window?.isVisible == true || overlaySuspended

    fun wasJustActivated(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs - focusGainedAt in 1..TAP_AFTER_FOCUS_MS

    fun videoHwnd(): com.sun.jna.Pointer? = videoWindow.hwnd()

    fun videoLive() = videoWindow.markLive()

    fun dismissOverlay(): Boolean = backDispatcher.dispatch() || actions.onDismissOverlay()

    fun setOverlaySuspended(suspended: Boolean) {
        if (suspended == overlaySuspended) return
        overlaySuspended = suspended
        ui.overlaySuspended = suspended
        DesktopCrashLog.trace("pip overlay suspend=" + suspended)
        onEdt {
            val pip = window ?: return@onEdt
            if (suspended) {
                resumeVisible = pip.isVisible
                if (pip.isVisible) pip.isVisible = false
                videoWindow.setVisible(false)
            } else {
                val restore = resumeVisible
                resumeVisible = false
                if (restore) {
                    pip.isVisible = true
                    pip.toFront()
                    videoWindow.setVisible(true)
                    videoWindow.placeBelow(DesktopWin32.hwndOf(pip))
                }
            }
        }
    }

    fun show() {
        DesktopCrashLog.trace("pip show")
        onEdt {
            videoWindow.resetBlack()
            val existing = window
            if (existing != null) {
                if (overlaySuspended) {
                    resumeVisible = true
                    DesktopCrashLog.trace("pip show deferred until overlay closes")
                    return@onEdt
                }
                if (!existing.isVisible) {
                    existing.isVisible = true
                    existing.toFront()
                }
                videoWindow.setVisible(true)
                videoWindow.placeBelow(DesktopWin32.hwndOf(existing))
                DesktopCrashLog.trace("pip reshow video visible=" + videoWindow.window()?.isVisible)
                return@onEdt
            }
            val pip = createWindow()
            window = pip
            videoWindow.show(pip.bounds, ownerWindow()?.let { owner -> DesktopWin32.hwndOf(owner) })
            if (overlaySuspended) {
                resumeVisible = true
                videoWindow.setVisible(false)
            } else {
                pip.isVisible = true
            }
            attachOwner(pip)
            videoWindow.placeBelow(DesktopWin32.hwndOf(pip))
            trackOwner(pip)
            applyCorners(pip)
            installKeyboard(pip)
            if (overlaySuspended) return@onEdt
            pip.toFront()
            pip.requestFocus()
            DesktopCrashLog.trace("pip focus owner=" + KeyboardFocusManager.getCurrentKeyboardFocusManager().focusedWindow)
            SwingUtilities.invokeLater {
                pip.requestFocus()
                DesktopCrashLog.trace("pip focus retry owner=" + KeyboardFocusManager.getCurrentKeyboardFocusManager().focusedWindow)
            }
        }
    }

    fun hide() {
        DesktopCrashLog.trace("pip hide")
        overlaySuspended = false
        ui.overlaySuspended = false
        ui.windowMinimized = false
        resumeVisible = false
        onEdt {
            window?.let { pip ->
                if (ui.fullscreen) exitFullscreen(pip)
                pip.isVisible = false
            }
            videoWindow.setVisible(false)
        }
    }

    fun dispose() {
        onEdt {
            ownerListener?.let { listener -> ownerRef?.removeComponentListener(listener) }
            ownerListener = null
            ownerRef = null
            dispatcher?.let { KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(it) }
            dispatcher = null
            window?.let { pip ->
                pip.isVisible = false
                pip.dispose()
            }
            window = null
            videoWindow.dispose()
            savedBounds = null
            overlaySuspended = false
            ui.overlaySuspended = false
            ui.windowMinimized = false
            resumeVisible = false
            ui.fullscreen = false
        }
    }

    fun setFullscreen(value: Boolean) {
        SwingUtilities.invokeLater {
            try {
                DesktopCrashLog.trace("pip fullscreen start value=" + value)
                val pip = window
                if (pip != null && value != ui.fullscreen) {
                    if (value) enterFullscreen(pip) else exitFullscreen(pip)
                }
                DesktopCrashLog.trace("pip fullscreen done state=" + ui.fullscreen)
            } catch (th: Throwable) {
                DesktopCrashLog.note("pip fullscreen failed: " + th)
                AppLog.e("DesktopPip: fullscreen failed", th)
            }
        }
    }

    private fun createWindow(): ComposeWindow {
        val pip = ComposeWindow()
        pip.isUndecorated = true
        pip.isResizable = false
        pip.isLocationByPlatform = false
        pip.background = java.awt.Color(0, 0, 0, 0)
        pip.setContent {
            DesktopThemeHost {
                CompositionLocalProvider(
                    LocalPlayerSheetStyle provides true,
                    LocalPlatformBackDispatcher provides backDispatcher,
                ) {
                    content()
                }
            }
        }
        if (DesktopPlayer.directVideoEnabled) applyTransparency(pip)
        val bounds = initialBounds()
        pip.bounds = bounds
        pip.addWindowListener(object : WindowAdapter() {
            override fun windowClosing(event: WindowEvent) {
                DesktopCrashLog.note("pip windowClosing")
                actions.onClose()
            }

            override fun windowGainedFocus(event: WindowEvent) {
                focusGainedAt = System.currentTimeMillis()
                DesktopCrashLog.trace("pip focus gained")
            }

            override fun windowLostFocus(event: WindowEvent) {
                DesktopCrashLog.trace("pip focus lost")
            }

            override fun windowIconified(event: WindowEvent) {
                ui.windowMinimized = true
            }

            override fun windowDeiconified(event: WindowEvent) {
                ui.windowMinimized = false
            }
        })
        return pip
    }

    private fun applyTransparency(pip: ComposeWindow) {
        val applied = runCatching {
            ComposeWindow::class.java
                .getMethod("setTransparent", Boolean::class.javaPrimitiveType)
                .invoke(pip, true)
        }.onFailure {
            DesktopCrashLog.note("pip transparent failed: " + it)
            AppLog.e("DesktopPip: transparent failed", it)
        }.isSuccess
        DesktopCrashLog.trace("pip transparent applied=" + applied + " displayable=" + pip.isDisplayable)
    }

    private fun initialBounds(): Rectangle {
        val owner = ownerWindow()
        if (owner != null && owner.isShowing) return anchoredBounds(owner)
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
        return Rectangle(
            screen.x + screen.width - DEFAULT_WIDTH - MARGIN,
            screen.y + MARGIN,
            DEFAULT_WIDTH,
            DEFAULT_HEIGHT,
        )
    }

    private fun anchoredBounds(owner: java.awt.Window): Rectangle = anchoredPipBounds(owner.bounds)

    private fun applyCorners(pip: ComposeWindow) {
        val hwnd = DesktopWin32.hwndOf(pip)
        val scale = pipDisplayScale(pip.graphicsConfiguration)
        val radius = (CORNER_DP * scale).toInt().coerceAtLeast(1)
        // AWT 宽高是逻辑单位，SetWindowRgn 需要物理像素，否则高 DPI 下窗口被裁成左上角一块
        val widthPx = toPhysicalPixels(pip.width, scale)
        val heightPx = toPhysicalPixels(pip.height, scale)
        if (ui.fullscreen) {
            DesktopWin32.clearRegion(hwnd)
        } else {
            DesktopWin32.applyRoundedRegion(hwnd, widthPx, heightPx, radius)
        }
        videoWindow.applyCorners(ui.fullscreen, widthPx, heightPx, radius)
    }

    private fun trackOwner(pip: ComposeWindow) {
        val owner = ownerRef ?: ownerWindow() ?: return
        ownerRef = owner
        if (ownerListener != null) return
        val listener = object : ComponentAdapter() {
            override fun componentMoved(event: ComponentEvent) = syncBounds(pip)

            override fun componentResized(event: ComponentEvent) = syncBounds(pip)
        }
        owner.addComponentListener(listener)
        ownerListener = listener
    }

    private fun syncBounds(pip: ComposeWindow) {
        if (ui.fullscreen) return
        val owner = ownerRef ?: return
        if (!owner.isShowing) return
        val next = anchoredBounds(owner)
        if (pip.bounds == next) return
        pip.bounds = next
        videoWindow.setBounds(next)
        applyCorners(pip)
    }

    private fun attachOwner(pip: ComposeWindow) {
        val owner = ownerWindow() ?: return
        ownerRef = owner
        DesktopWin32.forceOwner(DesktopWin32.hwndOf(pip), DesktopWin32.hwndOf(owner))
    }

    private fun ownerWindow(): java.awt.Window? = java.awt.Window.getWindows()
        .firstOrNull { it is Frame && it.isVisible && it !== window && it !== videoWindow.window() }

    private fun enterFullscreen(pip: ComposeWindow) {
        savedBounds = pip.bounds
        ui.fullscreen = true
        DesktopCrashLog.trace("enter-fullscreen state-set")
        val bounds = pip.graphicsConfiguration?.bounds
            ?: GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds
        pip.bounds = bounds
        DesktopCrashLog.trace("enter-fullscreen bounds-set")
        videoWindow.setBounds(bounds)
        applyCorners(pip)
        pip.toFront()
        videoWindow.placeBelow(DesktopWin32.hwndOf(pip))
        pip.requestFocus()
        DesktopCrashLog.trace("enter-fullscreen focus-set")
    }

    private fun exitFullscreen(pip: ComposeWindow) {
        DesktopCrashLog.trace("exit-fullscreen begin")
        ui.fullscreen = false
        DesktopCrashLog.trace("exit-fullscreen state-set")
        val owner = ownerRef
        if (owner != null && owner.isShowing) {
            pip.bounds = anchoredBounds(owner)
        } else {
            savedBounds?.let { pip.bounds = it }
        }
        DesktopCrashLog.trace("exit-fullscreen bounds-set")
        videoWindow.setBounds(pip.bounds)
        savedBounds = null
        applyCorners(pip)
        attachOwner(pip)
        videoWindow.placeBelow(DesktopWin32.hwndOf(pip))
        DesktopCrashLog.trace("exit-fullscreen owner-set")
        pip.requestFocus()
        DesktopCrashLog.trace("exit-fullscreen focus-set")
    }

    private fun installKeyboard(pip: ComposeWindow) {
        val dispatcher = KeyEventDispatcher { event ->
            if (event.id != KeyEvent.KEY_PRESSED) {
                false
            } else if (KeyboardFocusManager.getCurrentKeyboardFocusManager().focusedWindow !== pip) {
                false
            } else {
                when (event.keyCode) {
                    KeyEvent.VK_ESCAPE -> {
                        DesktopCrashLog.trace("pip esc fullscreen=" + ui.fullscreen + " subtitle=" + ui.subtitlePanel.open)
                        postKeyAction {
                            if (!backDispatcher.dispatch() && !actions.onDismissOverlay()) {
                                if (ui.fullscreen) setFullscreen(false) else actions.onClose()
                            }
                        }
                        true
                    }

                    KeyEvent.VK_SPACE -> {
                        postKeyAction { actions.onPlayPause() }
                        true
                    }

                    KeyEvent.VK_LEFT -> {
                        postKeyAction { actions.onSeekStep(-SEEK_STEP_MS) }
                        true
                    }

                    KeyEvent.VK_RIGHT -> {
                        postKeyAction { actions.onSeekStep(SEEK_STEP_MS) }
                        true
                    }

                    else -> false
                }
            }
        }
        this.dispatcher = dispatcher
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(dispatcher)
    }

    private fun postKeyAction(block: () -> Unit) {
        SwingUtilities.invokeLater {
            try {
                block()
            } catch (th: Throwable) {
                DesktopCrashLog.note("pip key action failed: " + th)
                AppLog.e("DesktopPip: key action failed", th)
            }
        }
    }

    private fun onEdt(block: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeLater(block)
    }

    private companion object {

        private const val TAP_AFTER_FOCUS_MS = 600L

        private const val SEEK_STEP_MS = 10_000L
    }
}

private const val DEFAULT_WIDTH = 480

private const val DEFAULT_HEIGHT = 270

private const val MARGIN = 24

private const val TOP_OFFSET_DP = 90

private const val CORNER_DP = 16.0

// 小窗锚点只做逻辑坐标运算；AWT bounds 已是逻辑单位，不能再乘 DPI 缩放
internal fun anchoredPipBounds(owner: Rectangle): Rectangle {
    val topInset = TOP_OFFSET_DP + MARGIN
    return Rectangle(
        owner.x + owner.width - DEFAULT_WIDTH - MARGIN,
        owner.y + topInset,
        DEFAULT_WIDTH,
        DEFAULT_HEIGHT,
    )
}

internal fun pipDisplayScale(configuration: GraphicsConfiguration?): Float {
    val scale = configuration?.defaultTransform?.scaleY ?: 1.0
    return if (scale > 0.0) scale.toFloat() else 1f
}

internal fun toPhysicalPixels(logical: Int, scale: Float): Int =
    (logical * scale).roundToInt()
