package com.github.avbox.osc.sourcedata

import org.json.JSONObject

interface SpiderHost {

    val name: String?

    val key: String?

    fun home(filter: Boolean): String?

    fun homeVideo(): String?

    fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String?

    fun detail(ids: List<String>): String?

    fun search(key: String?, quick: Boolean): String?

    fun play(flag: String?, id: String, vipFlags: List<String>?): String?

    fun live(url: String?): String? = ""

    fun action(action: String): String? = null

    fun proxyLocal(params: Map<String, String>?): ProxyPayload? = null

    fun isVideoFormat(url: String?): Boolean = false

    fun manualVideoCheck(): Boolean = false

    fun jsonExt(key: String, jxs: LinkedHashMap<String, String>, url: String): JSONObject? = null

    fun jsonExtMix(flag: String, key: String, name: String, jxs: LinkedHashMap<String, HashMap<String, String>>, url: String): JSONObject? = null

    fun searchDanmuUi(name: String, episode: String, longClick: Boolean) {}

    fun hasDanmuSearchUi(): Boolean = false

    fun cancel() {}

    fun destroy() {}
}
