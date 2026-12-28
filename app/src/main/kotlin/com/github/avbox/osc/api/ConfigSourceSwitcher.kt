package com.github.avbox.osc.api

import com.github.avbox.osc.util.ApiLineSignal
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys

import java.util.ArrayList

internal class ConfigSourceSwitcher(private val owner: ApiConfig) {

    fun switchApiCollectionIfNeeded(apiUrl: String, jsonStr: String): Boolean {
        val apiLines = ConfigParser.parseApiCollection(jsonStr)
        if (apiLines.isEmpty()) {
            return false
        }
        val firstApi = firstApiLine(apiLines)
        if (firstApi.isEmpty() || firstApi == apiUrl) {
            return false
        }
        val followLive = ApiConfig.isLiveFollowVod()
        KV.put(KVKeys.API_LINE_LIST, apiLines)
        KV.put(KVKeys.API_LINE_SOURCE, apiUrl)
        KV.put(KVKeys.API_URL, firstApi)
        HistoryHelper.setApiHistory(apiUrl)
        if (followLive) {
            KV.put(KVKeys.LIVE_API_URL, firstApi)
            HistoryHelper.setLiveApiHistory(firstApi)
            HistoryHelper.clearLiveApiLineList()
        }
        owner.invalidateVodConfig()
        ApiLineSignal.notifyChanged()
        return true
    }

    fun switchLiveApiCollectionIfNeeded(apiUrl: String, jsonStr: String): Boolean {
        val apiLines = ConfigParser.parseApiCollection(jsonStr)
        if (apiLines.isEmpty()) {
            return false
        }
        val firstApi = firstApiLine(apiLines)
        if (firstApi.isEmpty() || firstApi == apiUrl) {
            return false
        }
        KV.put(KVKeys.LIVE_API_LINE_LIST, apiLines)
        KV.put(KVKeys.LIVE_API_LINE_SOURCE, apiUrl)
        val followLive = ApiConfig.isLiveFollowVod()
        KV.put(KVKeys.LIVE_API_URL, firstApi)
        if (followLive) {
            KV.put(KVKeys.API_URL, firstApi)
            HistoryHelper.setApiHistory(firstApi)
        }
        HistoryHelper.setLiveApiHistory(apiUrl)
        owner.clearLiveConfigResult()
        owner.clearLiveHosts()
        ApiLineSignal.notifyChanged()
        return true
    }

    fun clearLiveApiLinesIfUnmatched(apiUrl: String) {
        if (apiUrl.isEmpty()) return
        if (!HistoryHelper.isLiveApiLineUrl(apiUrl) && !HistoryHelper.isLiveApiLineSource(apiUrl)) {
            HistoryHelper.clearLiveApiLineList()
        }
    }

    fun clearApiLinesIfUnmatched(apiUrl: String) {
        val apiLines: ArrayList<String> = KV.get(KVKeys.API_LINE_LIST, ArrayList<String>())
        if (apiLines.isEmpty()) {
            return
        }
        for (apiLine in apiLines) {
            if (apiUrl == HistoryHelper.apiLineUrl(apiLine)) {
                return
            }
        }
        HistoryHelper.clearApiLineList()
    }

    private fun firstApiLine(apiLines: ArrayList<String>): String {
        for (line in apiLines) {
            val url = HistoryHelper.apiLineUrl(line)
            if (url.isNotEmpty()) {
                return url
            }
        }
        return ""
    }
}
