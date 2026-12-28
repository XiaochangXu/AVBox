package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveSettingGroup
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.bean.SourceBean
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedHashMap

internal class ConfigSnapshot(
    sources: Map<String, SourceBean> = emptyMap(),
    homeSource: SourceBean? = null,
    defaultParse: ParseBean? = null,
    parseBeans: List<ParseBean> = emptyList(),
    vipParseFlags: List<String> = emptyList(),
    danmaku: String = "",
    spider: String? = null,
    vodHosts: Map<String, String> = emptyMap(),
    liveHosts: Map<String, String> = emptyMap(),
    liveGroups: List<LiveChannelGroup> = emptyList(),
    liveSettingGroups: List<LiveSettingGroup> = emptyList(),
    loadedLiveConfigUrl: String = "",
) {
    val sources: Map<String, SourceBean> = Collections.unmodifiableMap(LinkedHashMap(sources))
    val homeSource: SourceBean? = homeSource
    val defaultParse: ParseBean? = defaultParse
    val parseBeans: MutableList<ParseBean> = Collections.unmodifiableList(ArrayList(parseBeans))
    val vipParseFlags: MutableList<String> = Collections.unmodifiableList(ArrayList(vipParseFlags))
    val danmaku: String = danmaku
    val spider: String? = spider
    val vodHosts: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(vodHosts))
    val liveHosts: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(liveHosts))
    val liveGroups: List<LiveChannelGroup> = Collections.unmodifiableList(ArrayList(liveGroups))
    val liveSettingGroups: List<LiveSettingGroup> = Collections.unmodifiableList(ArrayList(liveSettingGroups))
    val loadedLiveConfigUrl: String = loadedLiveConfigUrl

    fun copy(
        sources: Map<String, SourceBean> = this.sources,
        homeSource: SourceBean? = this.homeSource,
        defaultParse: ParseBean? = this.defaultParse,
        parseBeans: List<ParseBean> = this.parseBeans,
        vipParseFlags: List<String> = this.vipParseFlags,
        danmaku: String = this.danmaku,
        spider: String? = this.spider,
        vodHosts: Map<String, String> = this.vodHosts,
        liveHosts: Map<String, String> = this.liveHosts,
        liveGroups: List<LiveChannelGroup> = this.liveGroups,
        liveSettingGroups: List<LiveSettingGroup> = this.liveSettingGroups,
        loadedLiveConfigUrl: String = this.loadedLiveConfigUrl,
    ): ConfigSnapshot = ConfigSnapshot(
        sources = sources,
        homeSource = homeSource,
        defaultParse = defaultParse,
        parseBeans = parseBeans,
        vipParseFlags = vipParseFlags,
        danmaku = danmaku,
        spider = spider,
        vodHosts = vodHosts,
        liveHosts = liveHosts,
        liveGroups = liveGroups,
        liveSettingGroups = liveSettingGroups,
        loadedLiveConfigUrl = loadedLiveConfigUrl,
    )

    fun cleared(followLive: Boolean): ConfigSnapshot = copy(
        sources = emptyMap(),
        homeSource = null,
        defaultParse = null,
        parseBeans = emptyList(),
        vipParseFlags = emptyList(),
        danmaku = "",
        spider = null,
        vodHosts = emptyMap(),
        liveGroups = if (followLive) emptyList() else liveGroups,
        liveHosts = if (followLive) emptyMap() else liveHosts,
        liveSettingGroups = if (followLive) emptyList() else liveSettingGroups,
        loadedLiveConfigUrl = if (followLive) "" else loadedLiveConfigUrl,
    )
}
