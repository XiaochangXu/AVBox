package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.ProxyPayload
import com.github.avbox.osc.sourcedata.SpiderHost
import com.github.catvod.crawler.js.JsSpiderCore

import java.util.HashMap

class DesktopJsSpiderHost(
    private val core: JsSpiderCore,
    private val siteKey: String,
) : SpiderHost {

    override val name: String = siteKey

    override val key: String = siteKey

    override fun home(filter: Boolean): String? = core.homeContent(filter)

    override fun homeVideo(): String? = core.homeVideoContent()

    override fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String? =
        core.categoryContent(tid, pg, filter, extend)

    override fun detail(ids: List<String>): String? = core.detailContent(ids)

    override fun search(key: String?, quick: Boolean): String? = core.searchContent(key, quick)

    override fun play(flag: String?, id: String, vipFlags: List<String>?): String? =
        core.playerContent(flag, id, vipFlags)

    override fun live(url: String?): String? = core.liveContent(url)

    override fun action(action: String): String? = core.action(action)

    override fun isVideoFormat(url: String?): Boolean = core.isVideoFormat(url)

    override fun manualVideoCheck(): Boolean = core.manualVideoCheck()

    override fun proxyLocal(params: Map<String, String>?): ProxyPayload? = proxyPayloadOf(core.proxyLocal(params))

    override fun cancel() {
        core.cancelByTag()
    }

    override fun destroy() {
        core.destroy()
    }
}
