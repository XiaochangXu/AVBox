package com.github.avbox.osc.player.usecase

import com.github.avbox.osc.sourcedata.PlayUrlOptions
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.player.PlaybackDashSlot

object PlayerSwitchUseCase {

    @JvmStatic
    fun switchPlayer(): Boolean = true

    @JvmStatic
    fun encodeUrl(url: String?): String {
        return try {
            java.net.URLEncoder.encode(url, "UTF-8")
        } catch (e: Exception) {
            url ?: ""
        }
    }

    @JvmStatic
    fun firstUrlByArray(url: String?): String = PlayUrlOptions.first(url)

    @JvmStatic
    fun stopOther() {
        requireNotNull(AppContextHolder.context()) { "app instance not ready" }
        PlaybackDashSlot.data = null
    }
}
