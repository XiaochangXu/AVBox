package com.github.catvod.crawler.js

import android.content.Context

import com.github.catvod.crawler.Spider

import java.util.HashMap

class JsSpider(key: String, api: String, cls: Class<*>?) : Spider() {

    private val core = JsSpiderCore(key, api, cls)

    override fun init(context: Context?, extend: String?) {
        core.siteKey = siteKey
        core.init(extend)
    }

    override fun homeContent(filter: Boolean): String? = core.homeContent(filter)

    override fun homeVideoContent(): String? = core.homeVideoContent()

    override fun categoryContent(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String? =
        core.categoryContent(tid, pg, filter, extend)

    override fun detailContent(ids: List<String>?): String? = core.detailContent(ids)

    override fun searchContent(key: String?, quick: Boolean): String? = core.searchContent(key, quick)

    override fun playerContent(flag: String?, id: String, vipFlags: List<String>?): String? =
        core.playerContent(flag, id, vipFlags)

    override fun isVideoFormat(url: String?): Boolean = core.isVideoFormat(url)

    override fun manualVideoCheck(): Boolean = core.manualVideoCheck()

    override fun liveContent(url: String?): String? = core.liveContent(url)

    override fun cancelByTag() {
        core.cancelByTag()
    }

    override fun destroy() {
        core.destroy()
    }

    override fun proxyLocal(params: Map<String, String>?): Array<Any?>? = core.proxyLocal(params)

    override fun action(action: String): String? = core.action(action)
}
