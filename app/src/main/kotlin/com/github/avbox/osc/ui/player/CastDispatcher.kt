package com.github.avbox.osc.ui.player

import android.os.Handler
import android.os.Looper
import com.github.avbox.osc.bean.CastVideo
import com.github.avbox.osc.dlna.CastDevice
import com.github.avbox.osc.dlna.DLNACastManager
import com.github.avbox.osc.player.thirdparty.PlayerCatalog
import com.github.avbox.osc.player.thirdparty.RemoteTVBox
import java.io.IOException
import java.net.URLEncoder
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import org.json.JSONObject

/**
 * 投屏下发结果。只回结果不回文案，避免 controller 依赖 `R` / `Context.getString`，
 * 具体显示什么由调用方决定。
 */
internal sealed interface CastResult {

    data object Success : CastResult

    data object TvBoxFailed : CastResult

    data class DlnaFailed(val message: String?) : CastResult
}

/**
 * 投屏下发：TVBox 走 HTTP push（headers 需要按协议编码进 url），DLNA 走 AVTransport。
 *
 * 从 `CastSheetContent` 抽出的协议层。所有结果统一由主线程 handler 回抛，
 * Composable 只负责 toast 与关闭面板。
 */
internal object CastDispatcher {

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    fun cast(device: CastDevice, video: CastVideo, onResult: (CastResult) -> Unit) {
        if (device.type == CastDevice.TYPE_TVBOX) {
            castToTvBox(device, video, onResult)
        } else {
            castToDlna(device, video, onResult)
        }
    }

    /** 面板关闭时丢弃尚未回抛的结果，保持与原 `Handler` 同生共死的行为。 */
    fun cancelPendingResults() {
        mainHandler.removeCallbacksAndMessages(null)
    }

    private fun castToTvBox(device: CastDevice, video: CastVideo, onResult: (CastResult) -> Unit) {
        val url = try {
            val headers = video.headers
            if (headers.isEmpty()) {
                video.url
            } else {
                video.url + "@Headers=" +
                    URLEncoder.encode(JSONObject(headers).toString(), "UTF-8") + "@"
            }
        } catch (e: Exception) {
            mainHandler.post { onResult(CastResult.TvBoxFailed) }
            return
        }
        val params = HashMap<String, String>()
        params["do"] = "push"
        params["url"] = url
        try {
            RemoteTVBox.post("http://" + device.id + "/action", params, object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    mainHandler.post { onResult(CastResult.TvBoxFailed) }
                }

                override fun onResponse(call: Call, response: Response) {
                    val ok = try {
                        response.body.string() == "ok"
                    } finally {
                        response.close()
                    }
                    // 与原实现同序同线程：写 avalible 与 invalidate 先于成功回调。
                    mainHandler.post {
                        if (ok) {
                            RemoteTVBox.avalible = requireNotNull(device.id)
                            PlayerCatalog.invalidateCache()
                            onResult(CastResult.Success)
                        } else {
                            onResult(CastResult.TvBoxFailed)
                        }
                    }
                }
            })
        } catch (e: Exception) {
            mainHandler.post { onResult(CastResult.TvBoxFailed) }
        }
    }

    private fun castToDlna(device: CastDevice, video: CastVideo, onResult: (CastResult) -> Unit) {
        DLNACastManager.get().cast(device, video, object : DLNACastManager.CastCallback {
            override fun onResult(success: Boolean, msg: String?) {
                mainHandler.post {
                    onResult(if (success) CastResult.Success else CastResult.DlnaFailed(msg))
                }
            }
        })
    }
}
