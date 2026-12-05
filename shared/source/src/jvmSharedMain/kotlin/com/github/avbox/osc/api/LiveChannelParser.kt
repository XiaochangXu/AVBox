package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveChannelItem
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.ConfigDefaults
import com.github.avbox.osc.util.HeaderGuard
import com.github.avbox.osc.util.RegexUtils
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import java.util.ArrayList

object LiveChannelParser {

    @JvmStatic
    fun parse(livesArray: JsonArray, sourceName: (Int) -> String): List<LiveChannelGroup> {
        val groups = ArrayList<LiveChannelGroup>()
        var groupIndex = 0
        var channelNum = 0
        for (groupElement in livesArray) {
            if (!groupElement.isJsonObject) continue
            val groupJson = groupElement.asJsonObject
            val liveChannelGroup = LiveChannelGroup()
            liveChannelGroup.liveChannels = ArrayList()
            liveChannelGroup.groupIndex = groupIndex++
            val groupName = ConfigDefaults.safeJsonString(groupJson, "group", "").trim { it <= ' ' }
            val splitGroupName = RegexUtils.getPattern("_").split(groupName, 2)
            liveChannelGroup.groupName = splitGroupName[0]
            liveChannelGroup.groupPassword = if (splitGroupName.size > 1) splitGroupName[1] else ""
            var channelIndex = 0
            val channelArray = groupJson.get("channels")?.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            for (channelElement in channelArray) {
                if (!channelElement.isJsonObject) continue
                val obj = channelElement.asJsonObject
                val urls = ConfigDefaults.safeJsonStringList(obj, "urls")
                if (urls.isEmpty()) {
                    AppLog.i("echo-skip live channel without url: $obj")
                    continue
                }
                val liveChannelItem = LiveChannelItem()
                liveChannelItem.channelLogo = ConfigDefaults.safeJsonString(obj, "logo", "")
                liveChannelItem.channelEpg = ConfigDefaults.safeJsonString(obj, "epg", "")
                liveChannelItem.channelUa = ConfigDefaults.safeJsonString(obj, "ua", "")
                liveChannelItem.channelClick = ConfigDefaults.safeJsonString(obj, "click", "")
                liveChannelItem.channelFormat = ConfigDefaults.safeJsonString(obj, "format", "")
                liveChannelItem.channelOrigin = ConfigDefaults.safeJsonString(obj, "origin", "")
                liveChannelItem.channelReferer = ConfigDefaults.safeJsonString(obj, "referer", "")
                liveChannelItem.channelTvgId = ConfigDefaults.safeJsonString(obj, "tvg-id", "")
                liveChannelItem.channelTvgName = ConfigDefaults.safeJsonString(obj, "tvg-name", "")
                if (obj.has("parse")) {
                    runCatching { obj.get("parse").asInt }.onSuccess { liveChannelItem.channelParse = it }
                }
                ConfigParser.parseLiveCatchup(obj)?.let { liveChannelItem.channelCatchup = it }
                if (obj.has("header") && obj.get("header").isJsonObject) {
                    val headerObj = obj.getAsJsonObject("header")
                    val channelHeader = HashMap<String, String>()
                    for (entry in headerObj.entrySet()) {
                        if (entry.value == null || !entry.value.isJsonPrimitive) continue
                        val value = entry.value.asString
                        if (!HeaderGuard.isSendable(entry.key, value)) {
                            AppLog.i("echo-channel-header-skip:" + entry.key)
                            continue
                        }
                        channelHeader[entry.key] = value
                    }
                    liveChannelItem.channelHeader = channelHeader
                }
                val sourceNames = ArrayList<String>()
                val sourceUrls = ArrayList<String>()
                var index = 1
                for (url in urls) {
                    val splitText = RegexUtils.getPattern("\\$").split(url, 2)
                    sourceUrls.add(splitText[0])
                    sourceNames.add(splitText.getOrNull(1) ?: sourceName(index))
                    index++
                }
                val channelName = ConfigParser.parseLiveChannelName(obj, sourceUrls)
                if (channelName.isEmpty()) {
                    AppLog.i("echo-skip live channel without name/url: $obj")
                    continue
                }
                liveChannelItem.channelName = channelName
                liveChannelItem.channelSourceNames = sourceNames
                liveChannelItem.channelUrls = sourceUrls
                val channels = liveChannelGroup.liveChannels ?: continue
                if (mergeChannel(channels, liveChannelItem, sourceName)) {
                    liveChannelItem.channelIndex = channelIndex++
                    liveChannelItem.channelNum = ++channelNum
                }
            }
            groups.add(liveChannelGroup)
        }
        return groups
    }

    private fun mergeChannel(
        channelItems: ArrayList<LiveChannelItem>,
        newItem: LiveChannelItem,
        sourceName: (Int) -> String,
    ): Boolean {
        val oldItem = channelItems.firstOrNull { it.channelName == newItem.channelName }
        if (oldItem == null) {
            channelItems.add(newItem)
            return true
        }
        mergeUrls(oldItem, newItem, sourceName)
        return false
    }

    private fun mergeUrls(oldItem: LiveChannelItem, newItem: LiveChannelItem, sourceName: (Int) -> String) {
        val oldUrls = oldItem.channelUrls ?: ArrayList<String>().also { oldItem.channelUrls = it }
        val oldSourceNames = oldItem.channelSourceNames ?: ArrayList<String>().also { oldItem.channelSourceNames = it }
        while (oldSourceNames.size < oldUrls.size) {
            oldSourceNames.add(sourceName(oldSourceNames.size + 1))
        }
        val newUrls = newItem.channelUrls ?: return
        val newSourceNames = newItem.channelSourceNames
        for (i in newUrls.indices) {
            val url = newUrls[i]
            if (oldUrls.contains(url)) continue
            oldUrls.add(url)
            oldSourceNames.add(newSourceNames?.getOrNull(i) ?: sourceName(oldSourceNames.size + 1))
        }
        oldItem.channelUrls = oldUrls
        oldItem.channelSourceNames = oldSourceNames
    }
}
