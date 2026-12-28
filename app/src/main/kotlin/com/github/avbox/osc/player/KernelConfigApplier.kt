package com.github.avbox.osc.player

import com.github.avbox.osc.player.host.EngineSurfaceRenderViewFactory
import com.github.avbox.osc.player.host.EngineTextureRenderViewFactory
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.player.host.PlayerRenderViewFactory
import com.github.avbox.osc.util.AppLog

import org.json.JSONObject

object KernelConfigApplier {

    @JvmStatic
    fun applyConfig(videoView: PlayerKernelView?, playerCfg: JSONObject) {
        val settings = PlaybackSettingsStore.current
        var renderType = settings.playRender
        var exoDecode = settings.exoDecode
        var scale = settings.playScale
        renderType = playerCfg.optInt("pr", renderType)
        scale = playerCfg.optInt("sc", scale)
        exoDecode = playerCfg.optString("exo", exoDecode)
        val exoDecodeChanged = applyExoDecode(exoDecode)
        val renderViewFactory: PlayerRenderViewFactory = when (renderType) {
            1 -> EngineSurfaceRenderViewFactory.create()
            else -> EngineTextureRenderViewFactory.create()
        }
        if (videoView != null) {
            if (exoDecodeChanged && videoView.mediaPlayer is ExoPlayer) {
                videoView.requireKernelRebuild()
                AppLog.i("echo-exo-decode-changed: rebuild kernel on next start")
            }
            videoView.setRenderViewFactory(renderViewFactory)
            videoView.setScreenScaleType(scale)
        }
    }

    private fun applyExoDecode(exoDecode: String): Boolean {
        val prefer = "软解码" == exoDecode // i18n: keep
        if (ExoPlayer.isPreferSoftwareDecode() == prefer) return false
        ExoPlayer.setPreferSoftwareDecode(prefer)
        return true
    }
}
