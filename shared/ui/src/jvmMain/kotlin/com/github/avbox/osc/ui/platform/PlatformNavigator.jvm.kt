package com.github.avbox.osc.ui.platform

import java.awt.Desktop
import java.net.URI

actual object PlatformNavigator {

    actual fun openUrl(url: String): Boolean = try {
        val desktop = Desktop.getDesktop()
        if (!desktop.isSupported(Desktop.Action.BROWSE)) {
            false
        } else {
            desktop.browse(URI(url))
            true
        }
    } catch (e: Exception) {
        false
    }
}
