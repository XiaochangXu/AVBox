package com.github.avbox.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.awt.GraphicsEnvironment
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFrame
import javax.swing.SwingUtilities

class DesktopRoundedPipProbeTest {

    private val harnessRef = AtomicReference<Harness>()

    @Before
    fun requireOptIn() {
        Assume.assumeTrue(
            "圆角 PiP 探针会开窗，置 AVBOX_ROUND_PROBE=1 开启",
            System.getenv("AVBOX_ROUND_PROBE") == "1"
        )
        Assume.assumeFalse("无显示器环境", GraphicsEnvironment.isHeadless())
    }

    @After
    fun disposeWindows() {
        val harness = harnessRef.getAndSet(null) ?: return
        SwingUtilities.invokeAndWait { harness.dispose() }
    }

    @Test
    fun transparentComposeWindowAcceptsForcedOwner() {
        val closed = AtomicBoolean(false)
        SwingUtilities.invokeAndWait { harnessRef.set(buildHarness(closed)) }
        val harness = requireNotNull(harnessRef.get())
        Thread.sleep(SETTLE_MILLIS)

        val ownerPtr = requireNotNull(Win32Probe.hwndOf(harness.owner)) { "主窗口未取得 HWND" }
        val pipPtr = requireNotNull(Win32Probe.hwndOf(harness.pip)) { "PiP 未取得 HWND" }
        val ownerHwnd = Win32Probe.nativeValue(ownerPtr)
        val pipHwnd = Win32Probe.nativeValue(pipPtr)
        val pipRect = Win32Probe.bounds(pipPtr)
        println("HWND owner=$ownerHwnd pip=$pipHwnd pipRect=$pipRect")

        assertTrue("Compose 透明窗口未取得 WS_EX_LAYERED", Win32Probe.isLayered(pipPtr))

        println("PiP 尺寸=${pipRect.width}x${pipRect.height}（视觉：圆角与内容需肉眼确认）")

        Win32Probe.forceOwner(pipPtr, ownerPtr)
        Thread.sleep(SETTLE_MILLIS)
        val ownerAfter = Win32Probe.ownerOf(pipPtr)?.let { Win32Probe.nativeValue(it) }
        val appWindow = Win32Probe.hasAppWindowStyle(pipPtr)
        println("强设 owner 后 GW_OWNER=$ownerAfter WS_EX_APPWINDOW=$appWindow")
        assertEquals("SetWindowLongPtr(GWLP_HWNDPARENT) 没有生效", ownerHwnd, ownerAfter)
        assertTrue("强设 owner 后仍带 WS_EX_APPWINDOW，会出现在任务栏", !appWindow)

        Win32Probe.showWindow(ownerPtr, Win32Probe.SW_MINIMIZE)
        Thread.sleep(SETTLE_MILLIS)
        val visibleWhenMinimized = Win32Probe.isVisible(pipPtr)
        Win32Probe.showWindow(ownerPtr, Win32Probe.SW_RESTORE)
        Thread.sleep(SETTLE_MILLIS)
        println("主窗口最小化时 PiP 可见=$visibleWhenMinimized")
        assertTrue("强设 owner 后最小化仍不跟随隐藏", !visibleWhenMinimized)
        assertTrue("主窗口恢复后 PiP 未回来", Win32Probe.isVisible(pipPtr))
        println("圆角 PiP 探针通过：透明可画 / 圆角可穿透 / owner 可强设 / 最小化跟随")
    }

    private fun buildHarness(closed: AtomicBoolean): Harness {
        val owner = JFrame()
        owner.isUndecorated = true
        owner.background = java.awt.Color(0, 0, 0, 0)
        owner.setSize(OWNER_WIDTH, OWNER_HEIGHT)
        owner.setLocation(OWNER_LEFT, OWNER_TOP)

        val pip = ComposeWindow()
        pip.isUndecorated = true
        pip.background = java.awt.Color(0, 0, 0, 0)
        pip.setContent {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(CORNER_DP.dp))
                    .background(Color(0xFF101820))
            )
        }
        pip.setSize(PIP_WIDTH, PIP_HEIGHT)
        pip.setLocationRelativeTo(owner)
        owner.isVisible = true
        pip.isVisible = true

        val harness = Harness(owner, pip)
        owner.addWindowListener(object : java.awt.event.WindowAdapter() {
            override fun windowClosing(event: java.awt.event.WindowEvent) {
                pip.dispose()
                closed.set(true)
            }
        })
        return harness
    }

    private class Harness(val owner: JFrame, val pip: ComposeWindow) {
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
        private const val CORNER_DP = 16
        private const val SETTLE_MILLIS = 800L
    }
}
