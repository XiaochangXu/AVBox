package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog
import java.awt.Desktop
import java.net.URI

/** 用系统默认浏览器打开网页（配置中心、网盘扫码登录等 action 结果）。 */
internal object DesktopBrowser {

    private const val TAG = "DesktopBrowser"

    fun open(url: String): Boolean {
        val target = url.trim()
        if (target.isEmpty()) return false
        if (!target.startsWith("http://") && !target.startsWith("https://")) return false
        return try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(target))
                true
            } else {
                fallback(target)
            }
        } catch (th: Throwable) {
            AppLog.e(TAG, "open browser failed: " + th.message, th)
            fallback(target)
        }
    }

    private fun fallback(url: String): Boolean = runCatching {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        val command = when {
            os.contains("win") -> listOf("rundll32", "url.dll,FileProtocolHandler", url)
            os.contains("mac") -> listOf("open", url)
            else -> listOf("xdg-open", url)
        }
        ProcessBuilder(command).start()
        true
    }.getOrDefault(false)
}
