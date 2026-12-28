package com.github.avbox.desktop

import com.sun.jna.Pointer
import java.awt.BorderLayout
import java.awt.Canvas
import java.awt.Color
import java.awt.Rectangle
import javax.swing.JFrame

internal class DesktopVideoWindow {

    private var frame: JFrame? = null

    private var surface: Canvas? = null

    @Volatile
    private var paintBlack = true

    fun hwnd(): Pointer? = surface?.let { DesktopWin32.hwndOf(it) }

    fun resetBlack() {
        paintBlack = true
        frame?.repaint()
        DesktopCrashLog.trace("video window reset black")
    }

    fun markLive() {
        if (!paintBlack) return
        paintBlack = false
        DesktopCrashLog.trace("video window live")
    }

    fun window(): JFrame? = frame

    fun show(bounds: Rectangle, owner: Pointer?) {
        val created = ensure()
        created.bounds = bounds
        if (!created.isVisible) created.isVisible = true
        DesktopWin32.forceOwner(DesktopWin32.hwndOf(created), owner)
        DesktopCrashLog.trace(
            "video window show bounds=" + bounds + " hwnd=" + hwnd() + " visible=" + created.isVisible,
        )
    }

    fun setBounds(bounds: Rectangle) {
        val created = frame ?: return
        if (created.bounds == bounds) return
        created.bounds = bounds
        DesktopCrashLog.trace("video window bounds=" + bounds + " visible=" + created.isVisible)
    }

    fun setVisible(visible: Boolean) {
        val created = frame ?: return
        if (created.isVisible == visible) return
        created.isVisible = visible
    }

    fun applyCorners(fullscreen: Boolean, widthPx: Int, heightPx: Int, radius: Int) {
        val created = frame ?: return
        val hwnd = DesktopWin32.hwndOf(created)
        if (fullscreen) {
            DesktopWin32.clearRegion(hwnd)
        } else {
            DesktopWin32.applyRoundedRegion(hwnd, widthPx, heightPx, radius)
        }
    }

    fun placeBelow(above: Pointer?) {
        DesktopWin32.placeBelow(hwnd(), above)
    }

    fun dispose() {
        frame?.let { created ->
            created.isVisible = false
            created.dispose()
        }
        frame = null
        surface = null
        paintBlack = true
    }

    private fun ensure(): JFrame {
        frame?.let { return it }
        val created = JFrame()
        created.isUndecorated = true
        created.isResizable = false
        created.focusableWindowState = false
        created.background = Color.BLACK
        val canvas = object : Canvas() {
            override fun paint(g: java.awt.Graphics?) {
                if (!paintBlack || g == null) return
                val previous = g.color
                g.color = Color.BLACK
                g.fillRect(0, 0, width, height)
                g.color = previous
            }

            override fun update(g: java.awt.Graphics?) = paint(g)
        }
        canvas.background = Color.BLACK
        canvas.isFocusable = false
        created.contentPane.layout = BorderLayout()
        created.contentPane.add(canvas, BorderLayout.CENTER)
        frame = created
        surface = canvas
        return created
    }
}
