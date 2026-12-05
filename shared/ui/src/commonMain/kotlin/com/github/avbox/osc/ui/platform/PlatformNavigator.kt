package com.github.avbox.osc.ui.platform

expect object PlatformNavigator {

    fun openUrl(url: String): Boolean
}
