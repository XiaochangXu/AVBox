package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.api.ApiConfig
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.bean.SourceBean
import com.github.catvod.crawler.Spider
import org.json.JSONObject

/**
 * 播放内核读取配置数据的只读门面：player 包不再直接 import api 层。
 *
 * 依赖方向为 player → sourcedata → api，`sourcedata → api` 是项目认可的合法方向。
 */
object ApiQueries {

    fun source(key: String?): SourceBean? = ApiConfig.get().getSource(key)

    fun setCurrentPlaySourceKey(key: String?) = ApiConfig.get().setCurrentPlaySourceKey(key)

    fun vipParseFlags(): MutableList<String> = ApiConfig.get().vipParseFlags ?: mutableListOf()

    fun parseBeans(): MutableList<ParseBean> = ApiConfig.get().parseBeanList

    fun defaultParseBean(): ParseBean? = ApiConfig.get().defaultParseBean

    fun setDefaultParse(bean: ParseBean) = ApiConfig.get().setDefaultParse(bean)

    fun jsonExt(key: String, jxs: LinkedHashMap<String, String>, url: String): JSONObject? =
        ApiConfig.get().jsonExt(key, jxs, url)

    fun jsonExtMix(
        flag: String,
        key: String,
        name: String,
        jxs: LinkedHashMap<String, HashMap<String, String>>,
        url: String,
    ): JSONObject? = ApiConfig.get().jsonExtMix(flag, key, name, jxs, url)

    fun csp(source: SourceBean): Spider = ApiConfig.get().getCSP(source)

    fun hasDanmuSearchUi(): Boolean = ApiConfig.get().hasDanmuSearchUi()
}
