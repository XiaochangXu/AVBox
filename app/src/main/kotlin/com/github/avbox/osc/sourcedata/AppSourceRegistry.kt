package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.player.thirdparty.RemoteTVBox
import com.github.avbox.osc.util.AppLog
import com.github.catvod.crawler.Spider
import com.github.catvod.crawler.SpiderReaper
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object AppSourceRegistry : SourceRegistry {

    fun install() {
        SourceRegistry.install { this }
    }

    override fun source(key: String?): SourceBean? = ApiConfig.get().getSource(key)

    override fun sourceBeans(): List<SourceBean> = ApiConfig.get().getSourceBeanList()

    override fun homeSourceBean(): SourceBean? = ApiConfig.get().homeSourceBean()

    override fun spider(bean: SourceBean): SpiderHost = AppSpiderHost(ApiConfig.get().getCSP(bean), bean)

    override fun vipParseFlags(): List<String> = ApiConfig.get().vipParseFlags.orEmpty()

    override fun remoteGateway(): RemoteSourceGateway = AppRemoteGateway
}

private class AppSpiderHost(private val spider: Spider, private val bean: SourceBean) : SpiderHost {

    override val name: String?
        get() = bean.name

    override val key: String?
        get() = spider.siteKey ?: bean.key

    override fun home(filter: Boolean): String? = SpiderReaper.track(spider) { spider.homeContent(filter) }

    override fun homeVideo(): String? = SpiderReaper.track(spider) { spider.homeVideoContent() }

    override fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String? =
        SpiderReaper.track(spider) { spider.categoryContent(tid, pg, filter, extend) }

    override fun detail(ids: List<String>): String? = SpiderReaper.track(spider) { spider.detailContent(ids) }

    override fun search(key: String?, quick: Boolean): String? = SpiderReaper.track(spider) { spider.searchContent(key, quick) }

    override fun play(flag: String?, id: String, vipFlags: List<String>?): String? =
        SpiderReaper.track(spider) { spider.playerContent(flag, id, vipFlags) }

    override fun live(url: String?): String? = SpiderReaper.track(spider) { spider.liveContent(url) }

    override fun action(action: String): String? = SpiderReaper.track(spider) { spider.action(action) }

    override fun proxyLocal(params: Map<String, String>?): ProxyPayload? =
        SpiderReaper.track(spider) { toPayload(spider.proxyLocal(params)) }

    override fun isVideoFormat(url: String?): Boolean = SpiderReaper.track(spider) { spider.isVideoFormat(url) }

    override fun manualVideoCheck(): Boolean = SpiderReaper.track(spider) { spider.manualVideoCheck() }

    override fun destroy() {
        spider.destroy()
    }

    private fun toPayload(raw: Array<Any?>?): ProxyPayload? {
        if (raw == null || raw.size < 3) return null
        val status = (raw[0] as? Number)?.toInt() ?: 200
        val mime = raw[1]?.toString() ?: "application/octet-stream"
        val body = when (val stream = raw[2]) {
            null -> ByteArray(0)
            is InputStream -> stream.readBytes()
            is ByteArray -> stream
            else -> ByteArray(0)
        }
        val headers = (raw[3] as? Map<*, *>)?.entries?.associate { (key, value) ->
            key.toString() to value.toString()
        }
        return ProxyPayload(status, mime, body, headers)
    }
}

private object AppRemoteGateway : RemoteSourceGateway {

    override suspend fun post(api: String?, params: Map<String, String>?, header: Map<String, String>?): String? {
        return suspendCancellableCoroutine { cont ->
            RemoteTVBox.post(api, params, header, object : okhttp3.Callback {
                override fun onFailure(call: Call, e: IOException) {
                    AppLog.i("echo-remote-post-fail: ex=" + e)
                    cont.resume(null)
                }

                override fun onResponse(call: Call, response: Response) {
                    val body = try {
                        response.use { it.body.string() }
                    } catch (e: IOException) {
                        AppLog.i("echo-remote-post-fail: ex=" + e)
                        cont.resumeWithException(e)
                        return
                    }
                    cont.resume(body)
                }
            })
        }
    }
}
