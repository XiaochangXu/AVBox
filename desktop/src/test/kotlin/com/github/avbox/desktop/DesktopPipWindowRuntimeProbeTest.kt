package com.github.avbox.desktop

import androidx.compose.ui.awt.ComposeWindow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Before
import org.junit.Test
import java.awt.GraphicsEnvironment
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JFrame
import javax.swing.SwingUtilities

class DesktopPipWindowRuntimeProbeTest {

    private val ownerRef = AtomicReference<JFrame>()

    private val windowRef = AtomicReference<DesktopPipWindow>()

    @Before
    fun requireOptIn() {
        Assume.assumeTrue(
            "生产 PiP 窗口探针会开窗，置 AVBOX_PIP_WINDOW_PROBE=1 开启",
            System.getenv("AVBOX_PIP_WINDOW_PROBE") == "1",
        )
        Assume.assumeFalse("无显示器环境", GraphicsEnvironment.isHeadless())
    }

    @After
    fun disposeWindows() {
        SwingUtilities.invokeAndWait {
            windowRef.getAndSet(null)?.dispose()
            ownerRef.getAndSet(null)?.dispose()
        }
    }

    @Test
    fun pipWindowIsOwnedLayeredAndResizable() {
        val owner = JFrame()
        owner.isUndecorated = true
        owner.background = java.awt.Color(0, 0, 0, 0)
        owner.setSize(OWNER_WIDTH, OWNER_HEIGHT)
        owner.setLocation(OWNER_LEFT, OWNER_TOP)
        owner.isVisible = true
        ownerRef.set(owner)

        val ui = DesktopPlayerUi()
        ui.title = "probe"
        val window = DesktopPipWindow(ui, NoopActions)
        windowRef.set(window)
        window.show()
        Thread.sleep(SETTLE_MILLIS)

        assertTrue("PiP 窗口未出现", window.isShowing())
        val pip = pipWindow(owner)
        assertTrue("未找到 PiP 的 ComposeWindow", pip != null)
        val ownerHwnd = requireNotNull(Win32Probe.hwndOf(owner))
        val pipHwnd = requireNotNull(Win32Probe.hwndOf(requireNotNull(pip)))

        assertTrue("Compose 透明窗口未取得 WS_EX_LAYERED", Win32Probe.isLayered(pipHwnd))
        val ownerAfter = Win32Probe.ownerOf(pipHwnd)?.let { Win32Probe.nativeValue(it) }
        assertEquals("GW_OWNER 未指向主窗口", Win32Probe.nativeValue(ownerHwnd), ownerAfter)
        assertTrue("PiP 带 WS_EX_APPWINDOW，会出现在任务栏", !Win32Probe.hasAppWindowStyle(pipHwnd))

        val small = Win32Probe.bounds(pipHwnd)
        assertTrue("小窗尺寸异常：${small.width}x${small.height}", small.width in MIN_WIDTH..MAX_SMALL_WIDTH)

        window.setFullscreen(true)
        Thread.sleep(SETTLE_MILLIS)
        val full = Win32Probe.bounds(pipHwnd)
        println("全屏 bounds=${full.width}x${full.height}")
        assertTrue("全屏未铺开：${full.width}x${full.height}", full.width >= MIN_FULLSCREEN_WIDTH)
        assertTrue("全屏后 owner 丢失", Win32Probe.ownerOf(pipHwnd) != null)

        window.setFullscreen(false)
        Thread.sleep(SETTLE_MILLIS)
        val restored = Win32Probe.bounds(pipHwnd)
        println("还原 bounds=${restored.width}x${restored.height}")
        assertTrue("退出全屏未回到小窗尺寸", restored.width in MIN_WIDTH..MAX_SMALL_WIDTH)
        assertTrue("退出全屏后 owner 丢失", Win32Probe.ownerOf(pipHwnd) != null)
    }

    private fun pipWindow(owner: JFrame): ComposeWindow? = java.awt.Window.getWindows()
        .firstOrNull { it !== owner && it.isVisible && it is ComposeWindow } as ComposeWindow?

    private object NoopActions : DesktopPipWindow.Actions {

        override fun onPlayPause() = Unit

        override fun onSeek(positionMs: Long) = Unit

        override fun onSeekStep(deltaMs: Long) = Unit

        override fun onVolumeChange(value: Int) = Unit

        override fun onCycleAudio() = Unit

        override fun onCycleSubtitle() = Unit

        override fun onCycleSpeed() = Unit

        override fun onToggleFullscreen() = Unit

        override fun onSurfaceSize(width: Int, height: Int) = Unit

        override fun onClose() = Unit
    }

    private companion object {

        private const val OWNER_WIDTH = 900

        private const val OWNER_HEIGHT = 560

        private const val OWNER_LEFT = 80

        private const val OWNER_TOP = 80

        private const val SETTLE_MILLIS = 900L

        private const val MIN_WIDTH = 320

        private const val MAX_SMALL_WIDTH = 1400

        private const val MIN_FULLSCREEN_WIDTH = 1024
    }
}
