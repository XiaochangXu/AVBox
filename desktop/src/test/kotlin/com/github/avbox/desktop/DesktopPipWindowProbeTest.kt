package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposePanel
import androidx.compose.ui.graphics.Color
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.awt.Rectangle
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFrame
import javax.swing.JWindow
import javax.swing.SwingUtilities

class DesktopPipWindowProbeTest {

    private val harnessRef = AtomicReference<PipHarness>()

    @Before
    fun requireOptIn() {
        Assume.assumeTrue(
            "PiP 窗口探针需人工观察占位内容，置 AVBOX_PIP_PROBE=1 开启",
            System.getenv("AVBOX_PIP_PROBE") == "1"
        )
        Assume.assumeFalse("无显示器环境", GraphicsEnvironment.isHeadless())
    }

    @After
    fun disposeWindows() {
        val harness = harnessRef.getAndSet(null) ?: return
        SwingUtilities.invokeAndWait { harness.dispose() }
    }

    @Test
    fun keepsOwnedWindowSemantics() {
        val closed = AtomicBoolean(false)
        SwingUtilities.invokeAndWait { harnessRef.set(buildHarness(closed)) }
        val harness = requireNotNull(harnessRef.get())
        Thread.sleep(SETTLE_MILLIS)

        val ownerPtr = requireNotNull(Win32Probe.hwndOf(harness.owner)) { "主窗口未取得 HWND" }
        val pipPtr = requireNotNull(Win32Probe.hwndOf(harness.pip)) { "PiP 未取得 HWND" }
        val ownerHwnd = Win32Probe.nativeValue(ownerPtr)
        val pipHwnd = Win32Probe.nativeValue(pipPtr)
        val ownerRect = Win32Probe.bounds(ownerPtr)
        val pipRect = Win32Probe.bounds(pipPtr)
        println("HWND owner=$ownerHwnd pip=$pipHwnd ownerRect=$ownerRect pipRect=$pipRect")
        assertTrue("PiP 尺寸为 0（${pipRect.width}x${pipRect.height}）", pipRect.width > 0 && pipRect.height > 0)

        val centerX = pipRect.x + pipRect.width / 2
        val centerY = pipRect.y + pipRect.height / 2
        val centerStack = Win32Probe.topLevelsAt(centerX, centerY).map { Win32Probe.nativeValue(it) }
        println("PiP 中心点 ($centerX,$centerY) 覆盖它的顶层窗口=$centerStack")
        assertTrue("中心点没有任何顶层窗口覆盖 PiP（owner=$ownerHwnd pip=$pipHwnd）", centerStack.contains(pipHwnd))

        val overlap = ownerRect.intersection(pipRect)
        assertTrue("主窗口与 PiP 没有重叠区域，无法验证上下关系", overlap.width > 0 && overlap.height > 0)
        val overlapX = overlap.x + overlap.width / 2
        val overlapY = overlap.y + overlap.height / 2
        val overlapStack = Win32Probe.topLevelsAt(overlapX, overlapY).map { Win32Probe.nativeValue(it) }
        println("重叠点 ($overlapX,$overlapY) 覆盖它的顶层窗口=$overlapStack（owner=$ownerHwnd pip=$pipHwnd）")
        assertTrue("重叠区里 PiP 与主窗口应同时覆盖该点", overlapStack.contains(pipHwnd) && overlapStack.contains(ownerHwnd))

        val pipOwner = Win32Probe.ownerOf(pipPtr)
        val appWindow = Win32Probe.hasAppWindowStyle(pipPtr)
        println("PiP owner=${pipOwner?.let { Win32Probe.nativeValue(it) }} WS_EX_APPWINDOW=$appWindow")
        assertTrue("PiP 没有 owner，不是 owned 窗口", pipOwner != null)
        assertTrue("PiP 带 WS_EX_APPWINDOW，会出现在任务栏", !appWindow)

        val layeredWithoutPip = Win32Probe.isLayered(ownerPtr)
        SwingUtilities.invokeAndWait { harness.pip.isVisible = false }
        Thread.sleep(SETTLE_MILLIS)
        val layeredHiddenPip = Win32Probe.isLayered(ownerPtr)
        SwingUtilities.invokeAndWait { harness.pip.isVisible = true }
        Thread.sleep(SETTLE_MILLIS)
        val layeredWithPip = Win32Probe.isLayered(ownerPtr)
        println("主窗口 WS_EX_LAYERED：初值=$layeredWithoutPip 隐藏 PiP 后=$layeredHiddenPip 恢复 PiP 后=$layeredWithPip")
        assertTrue("探针主窗口本就未启用逐像素透明（环境问题，非判负）", layeredWithoutPip)
        assertTrue("PiP 存在时主窗口丢失 WS_EX_LAYERED（透明/圆角判死）", layeredWithPip)

        Win32Probe.showWindow(ownerPtr, Win32Probe.SW_MINIMIZE)
        Thread.sleep(SETTLE_MILLIS)
        val pipVisibleWhenMinimized = Win32Probe.isVisible(pipPtr)
        Win32Probe.showWindow(ownerPtr, Win32Probe.SW_RESTORE)
        Thread.sleep(SETTLE_MILLIS)
        println("主窗口最小化时 PiP 可见=$pipVisibleWhenMinimized")
        assertTrue("主窗口最小化时 PiP 未跟随隐藏（owned 语义判死）", !pipVisibleWhenMinimized)
        assertTrue("主窗口恢复后 PiP 未回来", Win32Probe.isVisible(pipPtr))

        val windowed = harness.pipBounds()
        SwingUtilities.invokeAndWait { harness.toggleFullscreen() }
        Thread.sleep(SETTLE_MILLIS)
        val fullscreen = harness.pipBounds()
        println("小窗矩形=$windowed 放大后=$fullscreen")
        assertEquals("放大后未铺满所在显示器", harness.screenBounds(), fullscreen)
        assertEquals("放大后主窗口丢失逐像素透明", true, Win32Probe.isLayered(ownerPtr))
        val fullscreenStack = Win32Probe.topLevelsAt(
            fullscreen.x + fullscreen.width / 2,
            fullscreen.y + fullscreen.height / 2
        ).map { Win32Probe.nativeValue(it) }
        println("放大后中心覆盖它的顶层窗口=$fullscreenStack")
        assertTrue("放大后中心没有被 PiP 覆盖", fullscreenStack.contains(pipHwnd))
        SwingUtilities.invokeAndWait { harness.toggleFullscreen() }
        Thread.sleep(SETTLE_MILLIS)
        assertEquals("缩回后未恢复原矩形", windowed, harness.pipBounds())
        assertTrue("缩回后 PiP 不可见", Win32Probe.isVisible(pipPtr))
        println("探针结束：几何与窗口语义均已核对")
    }

    private fun buildHarness(closed: AtomicBoolean): PipHarness {
        val owner = JFrame("AVBox 主窗口（探针模拟，关掉它即结束）")
        owner.isUndecorated = true
        owner.background = java.awt.Color(0, 0, 0, 0)
        owner.setSize(OWNER_WIDTH, OWNER_HEIGHT)
        owner.setLocation(OWNER_LEFT, OWNER_TOP)

        val pip = JWindow(owner)
        val panel = ComposePanel()
        panel.setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color(0xFF101820)))
            }
        }
        pip.contentPane = panel
        pip.addComponentListener(object : ComponentAdapter() {
            override fun componentResized(event: ComponentEvent) {
                panel.setBounds(0, 0, pip.width, pip.height)
            }
        })
        pip.setSize(PIP_WIDTH, PIP_HEIGHT)
        pip.setLocationRelativeTo(owner)
        owner.isVisible = true
        pip.isVisible = true
        panel.setBounds(0, 0, pip.width, pip.height)

        val harness = PipHarness(owner, pip)
        owner.addWindowListener(object : WindowAdapter() {
            override fun windowClosing(event: WindowEvent) {
                pip.dispose()
                closed.set(true)
            }
        })
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher { event ->
            val escape = event.id == KeyEvent.KEY_PRESSED && event.keyCode == KeyEvent.VK_ESCAPE
            if (escape) harness.toggleFullscreen()
            escape
        }
        return harness
    }

    private class PipHarness(val owner: JFrame, val pip: JWindow) {

        private var windowedBounds: Rectangle = pip.bounds

        fun pipBounds(): Rectangle = pip.bounds

        fun screenBounds(): Rectangle = pip.graphicsConfiguration.bounds

        fun toggleFullscreen() {
            if (pip.bounds == windowedBounds) {
                windowedBounds = pip.bounds
                pip.bounds = pip.graphicsConfiguration.bounds
            } else {
                pip.bounds = windowedBounds
            }
            println("PiP bounds -> ${pip.bounds}")
        }

        fun dispose() {
            pip.dispose()
            owner.dispose()
        }
    }

    private companion object {
        private const val OWNER_WIDTH = 900
        private const val OWNER_HEIGHT = 560
        private const val OWNER_LEFT = 80
        private const val OWNER_TOP = 80
        private const val PIP_WIDTH = 480
        private const val PIP_HEIGHT = 270
        private const val SETTLE_MILLIS = 600L
    }
}
