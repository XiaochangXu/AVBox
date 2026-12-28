package com.github.avbox.osc.player

import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.settings.PlaybackSettingsStore
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.util.AppLog
import org.json.JSONObject

class PlaybackConfigDelegate(private val host: Host) {

    interface Host {
        fun vod(): VodInfo?

        fun sourceBean(): SourceBean?

        fun playerCfg(): JSONObject?

        fun setPlayerCfg(cfg: JSONObject)

        fun commitPlayerCfg(mutate: (JSONObject) -> Unit, persist: Boolean): Boolean

        fun attemptState(): PlaybackAttemptState

        fun updateAttemptState(block: (PlaybackAttemptState) -> PlaybackAttemptState)
    }

    fun initPlayerCfg() {
        val cfg = try {
            JSONObject(requireNotNull(host.vod()).playerCfg)
        } catch (th: Throwable) {
            JSONObject()
        }
        try {
            val settings = PlaybackSettingsStore.current
            if (!cfg.has("pl")) {
                val source = host.sourceBean()
                val sourcePlayerType = if (source == null) -1 else source.playerType
                cfg.put("pl", if (sourcePlayerType == -1) settings.playType else sourcePlayerType)
            }
            val configuredType = cfg.optInt("pl", 2)
            if (configuredType == 0 || configuredType == 1 || !PlayerCatalog.exists(configuredType)) {
                cfg.put("pl", 2)
            }
            cfg.put("pr", settings.playRender)
            if (cfg.optInt("exoSet", 0) == 0) {
                cfg.put("exo", settings.exoDecode)
            }
            if (!cfg.has("sc")) {
                cfg.put("sc", settings.playScale)
            }
            if (!cfg.has("sp")) {
                cfg.put("sp", 1.0f)
            }
            if (!cfg.has("st")) {
                cfg.put("st", 0)
            }
            if (!cfg.has("et")) {
                cfg.put("et", 0)
            }
        } catch (th: Throwable) {
            AppLog.d("PlaybackController", "initPlayerCfg fill-up failed, keep parsed part")
        }
        host.setPlayerCfg(cfg)
    }

    fun setAllowSwitchPlayer(allow: Boolean) {
        host.updateAttemptState {
            if (allow) it.copy(allowSwitchPlayer = true) else it.copy(allowSwitchPlayer = false, autoSwitchedPlayerType = -1)
        }
    }

    fun setAllowDecodeFallback(allow: Boolean) {
        if (allow) return
        host.updateAttemptState { it.copy(hasAutoSwitchedDecode = true, autoSwitchedDecodeOld = null) }
    }

    fun playerCfgForPersist(): JSONObject? {
        val cfg = host.playerCfg() ?: return null
        return try {
            val copy = JSONObject(cfg.toString())
            val st = host.attemptState()
            if (st.autoSwitchedPlayerType >= 0) {
                copy.put("pl", st.autoSwitchedPlayerType)
            }
            if (st.autoSwitchedDecodeOld != null) {
                copy.put(st.autoSwitchedDecodeKey, st.autoSwitchedDecodeOld)
            }
            copy
        } catch (th: Throwable) {
            cfg
        }
    }

    fun syncDecodeFromGlobal() {
        val cfg = host.playerCfg() ?: return
        val st = host.attemptState()
        val autoExo = st.autoSwitchedDecodeOld != null && "exo" == st.autoSwitchedDecodeKey
        if (cfg.optInt("exoSet", 0) != 0 || autoExo) return
        val global = PlaybackSettingsStore.current.exoDecode
        if (cfg.optString("exo", "") == global) return
        host.commitPlayerCfg({ it.put("exo", global) }, false)
    }
}
