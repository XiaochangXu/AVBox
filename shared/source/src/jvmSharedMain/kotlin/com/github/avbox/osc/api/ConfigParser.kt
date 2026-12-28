package com.github.avbox.osc.api

import com.github.avbox.osc.bean.LiveChannelGroup
import com.github.avbox.osc.bean.LiveSettingItem
import com.github.avbox.osc.bean.LiveSourceBean
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.bean.ProxyRule
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.bean.SourceDepot
import com.github.avbox.osc.util.ConfigDefaults
import com.github.avbox.osc.util.HeaderGuard
import com.github.avbox.osc.util.HistoryHelper
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.RegexUtils
import com.github.avbox.osc.util.live.TxtSubscribe
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonSyntaxException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.ArrayList
import java.util.Base64
import java.util.Collections
import java.util.HashMap
import java.util.LinkedHashMap
import java.util.function.Supplier

object ConfigParser {

    private val gson = Gson()

    private fun isEmpty(text: String?): Boolean {
        return text == null || text.length == 0
    }

    @JvmStatic
    fun trimJsonObject(content: String?): String {
        if (content == null) {
            return ""
        }
        val trimContent = content.trim { it <= ' ' }
        val start = trimContent.indexOf("{")
        val end = trimContent.lastIndexOf("}")
        if (start >= 0 && end > start) {
            return trimContent.substring(start, end + 1)
        }
        return trimContent
    }

    @JvmStatic
    fun isLiveJsonContent(content: String?): Boolean {
        if (content == null) return false
        var text = content.trim { it <= ' ' }
        if (text.startsWith("\uFEFF")) text = text.substring(1).trim { it <= ' ' }
        return text.startsWith("{")
    }

    @JvmStatic
    fun extractLiveTextEpg(content: String?): String {
        if (content == null) return ""
        val text = content.replace("\r\n", "\n").replace('\r', '\n')
        val lines = RegexUtils.getPattern("\n").split(text)
        for (rawLine in lines) {
            var line = rawLine
            line = line.trim { it <= ' ' }
            if (line.startsWith("\uFEFF")) line = line.substring(1).trim { it <= ' ' }
            if (!line.startsWith("#EXTM3U")) continue
            var epg = extractQuotedAttr(line, "x-tvg-url")
            if (epg.isEmpty()) epg = extractQuotedAttr(line, "tvg-url")
            if (epg.isEmpty()) epg = extractQuotedAttr(line, "url-tvg")
            return epg
        }
        return ""
    }

    @JvmStatic
    fun extractQuotedAttr(line: String, key: String): String {
        val token = "$key=\""
        var start = line.indexOf(token)
        if (start < 0) return ""
        start += token.length
        val end = line.indexOf("\"", start)
        if (end < 0) return ""
        return line.substring(start, end).trim { it <= ' ' }
    }

    @JvmStatic
    fun parseSites(infoJson: JsonObject): List<SourceBean> {
        val sites: MutableList<SourceBean> = ArrayList()
        val sitesElement = infoJson.get("sites")
        if (sitesElement == null || !sitesElement.isJsonArray) return sites
        for (opt in sitesElement.asJsonArray) {
            if (opt == null || !opt.isJsonObject) continue
            val obj = opt.asJsonObject
            if (!obj.has("key") || !obj.has("type") || !obj.has("api")
                    || !obj.get("key").isJsonPrimitive || !obj.get("type").isJsonPrimitive || !obj.get("api").isJsonPrimitive) {
                AppLog.i("echo-skip incomplete site config: " + obj)
                continue
            }
            try {
                val sb = SourceBean()
                val siteKey = obj.get("key").asString.trim { it <= ' ' }
                sb.key = siteKey
                sb.name = if (obj.has("name") && obj.get("name").isJsonPrimitive) obj.get("name").asString.trim { it <= ' ' } else siteKey
                sb.type = obj.get("type").asInt
                sb.api = obj.get("api").asString.trim { it <= ' ' }
                sb.searchable = ConfigDefaults.safeJsonInt(obj, "searchable", 1)
                sb.quickSearch = ConfigDefaults.safeJsonInt(obj, "quickSearch", 1)
                sb.changeable = ConfigDefaults.safeJsonInt(obj, "changeable", 1)
                if (siteKey.startsWith("py_")) {
                    sb.filterable = 1
                } else {
                    sb.filterable = ConfigDefaults.safeJsonInt(obj, "filterable", 1)
                }
                sb.playerUrl = ConfigDefaults.safeJsonString(obj, "playUrl", "")
                sb.ext = ConfigDefaults.safeJsonString(obj, "ext", "")
                sb.jar = ConfigDefaults.safeJsonString(obj, "jar", "")
                sb.playerType = ConfigDefaults.safeJsonInt(obj, "playerType", -1)
                sb.categories = ConfigDefaults.safeJsonStringList(obj, "categories")
                sb.timeout = ConfigDefaults.safeJsonInt(obj, "timeout", 0)
                sb.clickSelector = ConfigDefaults.safeJsonString(obj, "click", "")
                sb.style = ConfigDefaults.safeJsonString(obj, "style", "")
                sb.icon = ConfigDefaults.safeJsonString(obj, "icon", "")
                sb.hide = ConfigDefaults.safeJsonInt(obj, "hide", 0)
                sb.indexs = ConfigDefaults.safeJsonInt(obj, "indexs", 0)
                sb.danmaku = ConfigDefaults.safeJsonInt(obj, "danmaku", 1)
                sb.header = parseHeaderObject(obj, "header")
                val extPreview = sb.ext
                AppLog.i("echo-site:" + sb.name + " icon:" + sb.icon
                        + " ext:" + (if (extPreview != null && extPreview.length > 160) extPreview.substring(0, 160) else extPreview))
                sites.add(sb)
            } catch (th: Throwable) {
                AppLog.i("echo-skip malformed site config: " + th)
            }
        }
        return sites
    }

    @JvmStatic
    fun parseParseBeans(infoJson: JsonObject): List<ParseBean> {
        val parseBeans: MutableList<ParseBean> = ArrayList()
        if (!infoJson.has("parses")) return parseBeans
        val parses = infoJson.get("parses")
        if (parses == null || !parses.isJsonArray) return parseBeans
        for (opt in parses.asJsonArray) {
            if (opt == null || !opt.isJsonObject) continue
            val obj = opt.asJsonObject
            val pb = ParseBean()
            pb.name = ConfigDefaults.safeJsonString(obj, "name", "")
            pb.url = ConfigDefaults.safeJsonString(obj, "url", "")
            val ext = if (obj.has("ext") && obj.get("ext").isJsonObject) obj.getAsJsonObject("ext").toString() else ""
            pb.ext = ext
            pb.type = ConfigDefaults.safeJsonInt(obj, "type", 0)
            if (pb.name.isNullOrEmpty() && pb.url.isNullOrEmpty()) continue
            parseBeans.add(pb)
        }
        return parseBeans
    }

    @JvmStatic
    fun parseFlags(infoJson: JsonObject): List<String> = ConfigDefaults.safeJsonStringList(infoJson, "flags")

    @JvmStatic
    fun parseLiveSources(infoJson: JsonObject): List<LiveSourceBean> {
        val result: MutableList<LiveSourceBean> = ArrayList()
        if (!infoJson.has("lives")) return result
        val lives = infoJson.get("lives")
        if (lives == null || !lives.isJsonArray) return result
        for (opt in lives.asJsonArray) {
            if (opt == null || !opt.isJsonObject) continue
            val obj = opt.asJsonObject
            val bean = LiveSourceBean()
            bean.name = ConfigDefaults.safeJsonString(obj, "name", "")
            bean.api = ConfigDefaults.safeJsonString(obj, "api", "")
            bean.type = ConfigDefaults.safeJsonInt(obj, "type", 0)
            bean.url = ConfigDefaults.safeJsonString(obj, "url", "")
            bean.jar = ConfigDefaults.safeJsonString(obj, "jar", "")
            bean.ext = ConfigDefaults.safeJsonString(obj, "ext", "")
            bean.epg = ConfigDefaults.safeJsonString(obj, "epg", "")
            bean.ua = ConfigDefaults.safeJsonString(obj, "ua", "")
            bean.timeout = ConfigDefaults.safeJsonInt(obj, "timeout", 0)
            bean.group = ConfigDefaults.safeJsonString(obj, "group", "")
            bean.header = parseHeaderObject(obj, "header")
            result.add(bean)
        }
        return result
    }

    @JvmStatic
    fun parseApiCollection(jsonStr: String?): ArrayList<String> {
        val apiLines = ArrayList<String>()
        try {
            val json = trimJsonObject(jsonStr)
            if (isEmpty(json)) {
                return apiLines
            }
            val infoJson = gson.fromJson(json, JsonObject::class.java)
            if (!isDepotJson(infoJson)) {
                return apiLines
            }
            for (item in SourceDepot.arrayFrom(infoJson.get("urls").asJsonArray)) {
                apiLines.add(HistoryHelper.buildApiLine(item.getName(), item.getUrl()))
            }
        } catch (ignored: Throwable) {
            AppLog.d("ApiConfig", "api lines parse failed, keep lines so far")
        }
        return apiLines
    }

    @JvmStatic
    fun isDepotJson(infoJson: JsonObject?): Boolean {
        if (infoJson == null || infoJson.has("sites")) return false
        if (!infoJson.has("urls")) return false
        val urls = infoJson.get("urls")
        return urls != null && urls.isJsonArray && urls.asJsonArray.size() > 0
    }

    @JvmStatic
    fun parseLiveSettingItems(livesGroups: JsonArray): ArrayList<LiveSettingItem> {
        val liveSettingItemList = ArrayList<LiveSettingItem>()
        for (i in 0 until livesGroups.size()) {
            val element = livesGroups.get(i)
            val jsonObject = if (element != null && element.isJsonObject) element.asJsonObject else null
            val defaultName = "线路" + (i + 1) // i18n: keep(数据默认名,进 bean 且被 ConfigParserTest 锁定)
            val name = try {
                if (jsonObject != null && jsonObject.has("name") && jsonObject.get("name").isJsonPrimitive) {
                    jsonObject.get("name").asString
                } else {
                    defaultName
                }
            } catch (ignored: Throwable) {
                defaultName
            }
            val liveSettingItem = LiveSettingItem()
            liveSettingItem.itemIndex = i
            liveSettingItem.itemName = name
            liveSettingItemList.add(liveSettingItem)
        }
        return liveSettingItemList
    }

    @JvmStatic
    fun parseHosts(hostsArray: JsonArray): MutableMap<String, String> {
        val hosts: MutableMap<String, String> = HashMap()
        for (i in 0 until hostsArray.size()) {
            val element = hostsArray.get(i)
            if (element == null || !element.isJsonPrimitive) continue
            val entry = element.asString
            val parts = RegexUtils.getPattern("=").split(entry, 2)
            if (parts.size == 2) {
                hosts[parts[0]] = parts[1]
            }
        }
        return hosts
    }

    @JvmStatic
    fun parseHeaderObject(obj: JsonObject?, key: String): MutableMap<String, String>? {
        if (obj == null || !obj.has(key) || !obj.get(key).isJsonObject) {
            return null
        }
        val header: MutableMap<String, String> = HashMap()
        for (entry in obj.getAsJsonObject(key).entrySet()) {
            if (entry.value == null || !entry.value.isJsonPrimitive) continue
            val name = entry.key
            val value = entry.value.asString
            if (!HeaderGuard.isSendable(name, value)) {
                AppLog.i("echo-site-header-skip:" + name)
                continue
            }
            header[name] = value
        }
        return if (header.isEmpty()) null else header
    }

    @JvmStatic
    fun parseLiveChannelName(obj: JsonObject?, sourceUrls: ArrayList<String>): String {
        if (obj != null && obj.has("name")) {
            val name = obj.get("name")
            if (name != null && name.isJsonPrimitive) {
                val text = name.asString.trim { it <= ' ' }
                if (text.isNotEmpty()) return text
            }
        }
        for (url in sourceUrls) {
            if (url.isNotEmpty()) return url
        }
        return ""
    }

    @JvmStatic
    fun parseLiveCatchup(obj: JsonObject?): JsonObject? {
        if (obj == null || !obj.has("catchup")) return null
        val catchup = obj.get("catchup")
        if (catchup == null || catchup.isJsonNull) return null
        if (catchup.isJsonObject) return catchup.asJsonObject
        if (!catchup.isJsonPrimitive) return null
        val catchupObj = JsonObject()
        catchupObj.addProperty("type", catchup.asString)
        val source = ConfigDefaults.safeJsonString(obj, "catchup-source", "")
        if (source.isNotEmpty()) catchupObj.addProperty("source", source)
        val replace = ConfigDefaults.safeJsonString(obj, "catchup-replace", "")
        if (replace.isNotEmpty()) catchupObj.addProperty("replace", replace)
        return catchupObj
    }

    @JvmStatic
    fun clanToAddress(lanLink: String, localFileBase: Supplier<String>): String {
        if (lanLink.startsWith("clan://localhost/")) {
            return lanLink.replace("clan://localhost/", localFileBase.get() + "file/")
        } else {
            val link = lanLink.substring(7)
            val end = link.indexOf('/')
            return "http://" + link.substring(0, end) + "/file/" + link.substring(end + 1)
        }
    }

    @JvmStatic
    fun clanContentFix(lanLink: String, content: String): String {
        val fix = lanLink.substring(0, lanLink.indexOf("/file/") + 6)
        return content.replace("clan://localhost/", fix).replace("file://", fix)
    }

    @JvmStatic
    fun fixContentPath(url: String, content: String, localFileBase: Supplier<String>): String {
        var url = url
        var content = content
        if (content.contains("\"./") || content.contains("\"../")) {
            url = url.replace("file://", "clan://localhost/")
            if (!url.startsWith("http") && !url.startsWith("clan://")) {
                url = "http://" + url
            }
            if (url.startsWith("clan://")) url = clanToAddress(url, localFileBase)
            content = content.replace("../", resolveRelative(url, "../"))
            content = content.replace("./", resolveRelative(url, "./"))
        }
        return content
    }

    @JvmStatic
    fun configUrl(apiUrl: String, localFileBase: Supplier<String>): ConfigUrl {
        var key: String? = null
        var configUrl = ""
        val pk = ";pk;"
        var apiUrl = apiUrl
        apiUrl = apiUrl.replace("file://", "clan://localhost/")
        if (apiUrl.contains(pk)) {
            val a = RegexUtils.getPattern(pk).split(apiUrl)
            key = a[1]
            if (apiUrl.startsWith("clan")) {
                configUrl = clanToAddress(a[0], localFileBase)
            } else if (apiUrl.startsWith("http")) {
                configUrl = a[0]
            } else {
                configUrl = "http://" + a[0]
            }
        } else if (apiUrl.startsWith("clan")) {
            configUrl = clanToAddress(apiUrl, localFileBase)
        } else if (!apiUrl.startsWith("http")) {
            configUrl = "http://" + apiUrl
        } else {
            configUrl = apiUrl
        }
        return ConfigUrl(configUrl, key)
    }

    @JvmStatic
    fun parseVodConfig(jsonStr: String, includeLive: Boolean, liveGroupIndex: Int): VodParseResult {
        val infoJson = gson.fromJson(jsonStr, JsonObject::class.java)
            ?: throw JsonSyntaxException("vod config root is null")
        val sitesElement = infoJson.get("sites")
        if (sitesElement == null || !sitesElement.isJsonArray) {
            throw IllegalArgumentException("vod config missing sites array")
        }
        val siteMap = LinkedHashMap<String, SourceBean>()
        for (sb in parseSites(infoJson)) {
            siteMap[sb.key.orEmpty()] = sb
        }
        val parses = ArrayList<ParseBean>()
        val parsedParses = parseParseBeans(infoJson)
        if (parsedParses.isNotEmpty()) {
            parses.addAll(parsedParses)
            addSuperParse(parses)
        }
        val vodHosts: Map<String, String> = if (infoJson.get("hosts")?.isJsonArray == true) {
            parseHosts(infoJson.getAsJsonArray("hosts"))
        } else {
            emptyMap()
        }
        val proxyRules: List<ProxyRule>? = if (infoJson.has("proxy")) {
            ProxyRule.arrayFrom(infoJson.get("proxy"))
        } else {
            null
        }
        val embeddedLive = if (includeLive) {
            buildLiveJsonResult(
                infoJson = infoJson,
                liveGroupIndex = liveGroupIndex,
                liveSpider = null,
                liveHosts = emptyMap(),
                clearGroupListWhenMissing = true,
            )
        } else {
            null
        }
        return VodParseResult(
            sourceJson = infoJson,
            sources = siteMap,
            parseBeans = parses,
            spider = ConfigDefaults.safeJsonString(infoJson, "spider", ""),
            jarCache = ConfigDefaults.safeJsonString(infoJson, "jarCache", "true"),
            danmaku = ConfigDefaults.safeJsonString(infoJson, "danmaku", ""),
            vipParseFlags = ConfigDefaults.safeJsonStringList(infoJson, "flags"),
            vodHosts = vodHosts,
            proxyRules = proxyRules,
            embeddedLive = embeddedLive,
        )
    }

    @JvmStatic
    fun selectHomeSource(sources: Map<String, SourceBean>, preferredKey: String?): SourceBean? {
        if (!preferredKey.isNullOrEmpty()) {
            val exact = sources[preferredKey]
            if (exact != null) return exact
        }
        for (bean in sources.values) {
            if (!bean.isHidden()) return bean
        }
        return sources.values.firstOrNull()
    }

    @JvmStatic
    fun selectDefaultParse(parses: List<ParseBean>, preferredName: String?): Pair<List<ParseBean>, ParseBean?> {
        if (parses.isEmpty()) return Pair(emptyList(), null)
        var targetIndex = -1
        if (!preferredName.isNullOrEmpty()) {
            for (i in parses.indices) {
                if (parses[i].name == preferredName) targetIndex = i
            }
        }
        if (targetIndex < 0) targetIndex = 0
        val marked = markDefaultAt(parses, targetIndex)
        return Pair(marked.first, marked.second)
    }

    @JvmStatic
    fun markDefaultParse(parses: List<ParseBean>, target: ParseBean): Pair<List<ParseBean>, ParseBean?> {
        var index = parses.indexOfFirst { it === target }
        if (index < 0) {
            index = parses.indexOfFirst { it.name == target.name && it.url == target.url }
        }
        if (index < 0) return Pair(parses, null)
        return markDefaultAt(parses, index)
    }

    @JvmStatic
    fun parseLiveContent(content: String, liveGroupIndex: Int, sourceName: (Int) -> String): LiveParseResult {
        val jsonContent = trimJsonObject(content)
        if (jsonContent.isNotEmpty()) {
            try {
                val infoJson = gson.fromJson(jsonContent, JsonObject::class.java)
                if (infoJson != null && infoJson.has("lives")) {
                    return buildStandaloneLiveJson(infoJson, liveGroupIndex)
                }
            } catch (ignored: Throwable) {
                AppLog.d("ApiConfig", "live config json parse failed, fallback to text")
            }
        }
        if (isLiveJsonContent(content)) {
            val infoJson = gson.fromJson(jsonContent, JsonObject::class.java)
                ?: throw JsonSyntaxException("live config root is null")
            return buildStandaloneLiveJson(infoJson, liveGroupIndex)
        }
        val livesArray = TxtSubscribe.parseToJsonArray(content)
        return LiveParseResult(
            liveSpider = "",
            liveHosts = emptyMap(),
            liveGroups = LiveChannelParser.parse(livesArray, sourceName),
            livesGroupList = JsonArray(),
            liveSettingItems5 = emptyList(),
            updateLineKv = true,
            epgUrl = extractLiveTextEpg(content),
            liveWebHeader = null,
            connectTimeoutIndex = null,
            spiderSpec = null,
            isText = true,
        )
    }

    @JvmStatic
    fun parseLiveLine(livesOBJ: JsonObject): LiveLineResult {
        return try {
            buildLiveLine(livesOBJ)
        } catch (th: Throwable) {
            AppLog.e("ApiConfig", th)
            failedLiveLine()
        }
    }

    @JvmStatic
    fun parseLiveChannels(livesArray: JsonArray, sourceName: (Int) -> String): List<LiveChannelGroup> {
        return LiveChannelParser.parse(livesArray, sourceName)
    }

    @JvmStatic
    fun parseDefaultAdHosts(jsonText: String): List<String> {
        return try {
            val root = gson.fromJson(jsonText, JsonObject::class.java) ?: return emptyList()
            val ads = root.get("ads")
            if (ads == null || !ads.isJsonArray) return emptyList()
            val result = ArrayList<String>()
            for (item in ads.asJsonArray) {
                if (item != null && item.isJsonPrimitive) result.add(item.asString)
            }
            result
        } catch (th: Throwable) {
            AppLog.e("ApiConfig", th)
            emptyList()
        }
    }

    private fun addSuperParse(parseBeanList: MutableList<ParseBean>) {
        val superPb = ParseBean()
        // i18n: keep —— 解析名参与 DEFAULT_PARSE 持久化与比较,不能翻
        superPb.name = "超级解析"
        superPb.url = "SuperParse"
        superPb.ext = ""
        superPb.type = 4
        parseBeanList.add(0, superPb)
    }

    private fun buildStandaloneLiveJson(infoJson: JsonObject, liveGroupIndex: Int): LiveParseResult {
        val liveHosts: Map<String, String> = if (infoJson.get("hosts")?.isJsonArray == true) {
            parseHosts(infoJson.getAsJsonArray("hosts"))
        } else {
            emptyMap()
        }
        return buildLiveJsonResult(
            infoJson = infoJson,
            liveGroupIndex = liveGroupIndex,
            liveSpider = ConfigDefaults.safeJsonString(infoJson, "spider", ""),
            liveHosts = liveHosts,
            clearGroupListWhenMissing = false,
        )
    }

    private fun buildLiveJsonResult(
        infoJson: JsonObject,
        liveGroupIndex: Int,
        liveSpider: String?,
        liveHosts: Map<String, String>,
        clearGroupListWhenMissing: Boolean,
    ): LiveParseResult {
        val livesElement = infoJson.get("lives")
        val livesArray = if (livesElement != null && livesElement.isJsonArray) livesElement.asJsonArray else null
        val groupList = if (livesArray != null) {
            livesArray.deepCopy()
        } else if (clearGroupListWhenMissing) {
            JsonArray()
        } else {
            null
        }
        val items5 = if (livesArray != null) {
            try {
                parseLiveSettingItems(livesArray)
            } catch (e: Exception) {
                AppLog.e("ApiConfig", e)
                ArrayList()
            }
        } else {
            ArrayList<LiveSettingItem>()
        }
        val line = selectLiveLine(livesArray, liveGroupIndex)
        if (line != null) {
            return LiveParseResult(
                liveSpider = liveSpider,
                liveHosts = liveHosts,
                liveGroups = line.groups,
                livesGroupList = groupList,
                liveSettingItems5 = items5,
                updateLineKv = line.updateLineKv,
                epgUrl = line.epgUrl,
                liveWebHeader = line.liveWebHeader,
                connectTimeoutIndex = line.connectTimeoutIndex,
                spiderSpec = line.spiderSpec,
            )
        }
        return LiveParseResult(
            liveSpider = liveSpider,
            liveHosts = liveHosts,
            liveGroups = emptyList(),
            livesGroupList = groupList,
            liveSettingItems5 = items5,
            updateLineKv = false,
            epgUrl = "",
            liveWebHeader = null,
            connectTimeoutIndex = null,
            spiderSpec = null,
        )
    }

    private fun selectLiveLine(livesArray: JsonArray?, liveGroupIndex: Int): LiveLineResult? {
        if (livesArray == null || livesArray.size() == 0) return null
        val index = if (liveGroupIndex < 0 || liveGroupIndex >= livesArray.size()) 0 else liveGroupIndex
        val element = livesArray.get(index)
        if (element == null || !element.isJsonObject) return null
        return parseLiveLine(element.asJsonObject)
    }

    private fun buildLiveLine(livesOBJ: JsonObject): LiveLineResult {
        val proxyUrl = findProxyUrl(livesOBJ)
        val url: String
        var spiderSpec: LiveSpiderSpec? = null
        if (proxyUrl != null) {
            var fixUrl = ConfigDefaults.checkReplaceProxy(proxyUrl)
            val extUrl = queryParameter(fixUrl, "ext")
            if (!extUrl.isNullOrEmpty()) {
                val decodedExt = if (extUrl.startsWith("http") || extUrl.startsWith("clan://")) {
                    extUrl
                } else {
                    String(decodeBase64(extUrl), StandardCharsets.UTF_8)
                }
                val extUrlFix = encodeBase64Url(decodedExt.toByteArray(StandardCharsets.UTF_8))
                fixUrl = replaceQueryParameter(fixUrl, "ext", extUrlFix)
            }
            url = fixUrl
        } else {
            val api = if (livesOBJ.has("api") && livesOBJ.get("api").isJsonPrimitive) {
                livesOBJ.get("api").asString.trim { it <= ' ' }
            } else {
                ""
            }
            val type = if (livesOBJ.has("type") && livesOBJ.get("type").isJsonPrimitive) {
                livesOBJ.get("type").asString
            } else {
                if (isLiveSpiderApi(api)) "3" else "0"
            }
            if (type != "0" && type != "3") {
                AppLog.i("echo-live-unsupported-type:" + type + " api:" + api)
                return failedLiveLine()
            }
            var fixUrl = if (livesOBJ.has("url") && livesOBJ.get("url").isJsonPrimitive) {
                livesOBJ.get("url").asString
            } else {
                ""
            }
            if (fixUrl.isEmpty()) fixUrl = api
            AppLog.i("echo-liveurl" + fixUrl)
            if (!fixUrl.startsWith("http://127.0.0.1")) {
                if (fixUrl.startsWith("http")) {
                    fixUrl = encodeBase64Url(fixUrl.toByteArray(StandardCharsets.UTF_8))
                }
                fixUrl = "http://127.0.0.1:9978/proxy?do=live&type=txt&ext=" + fixUrl
            }
            if (type == "3") {
                val jarUrl = ConfigDefaults.safeJsonString(livesOBJ, "jar", "").trim { it <= ' ' }
                spiderSpec = LiveSpiderSpec(api, jarUrl, liveExt(livesOBJ))
            }
            url = fixUrl
        }

        val epg = if (livesOBJ.has("epg") && livesOBJ.get("epg").isJsonPrimitive) {
            livesOBJ.get("epg").asString
        } else {
            ""
        }
        val timeoutIndex = if (livesOBJ.has("timeout") && livesOBJ.get("timeout").isJsonPrimitive) {
            val raw = runCatching { livesOBJ.get("timeout").asInt }.getOrNull()
            if (raw != null) {
                val timeout = Math.max(5, Math.min(30, raw))
                (timeout + 4) / 5 - 1
            } else {
                null
            }
        } else {
            null
        }
        val liveHeader: Map<String, String>? = when {
            livesOBJ.has("header") && livesOBJ.get("header").isJsonObject -> {
                val header = HashMap<String, String>()
                for (entry in livesOBJ.getAsJsonObject("header").entrySet()) {
                    val valueElement = entry.value
                    if (valueElement == null || !valueElement.isJsonPrimitive) continue
                    val value = valueElement.asString
                    if (!HeaderGuard.isSendable(entry.key, value)) {
                        AppLog.i("echo-live-header-skip:" + entry.key)
                        continue
                    }
                    header[entry.key] = value
                }
                header
            }
            livesOBJ.has("ua") -> {
                val ua = ConfigDefaults.safeJsonString(livesOBJ, "ua", "")
                if (HeaderGuard.isSendable("User-Agent", ua)) {
                    val header = HashMap<String, String>()
                    header["User-Agent"] = ua
                    header
                } else {
                    AppLog.i("echo-live-header-skip:User-Agent")
                    null
                }
            }
            else -> null
        }

        val group = LiveChannelGroup()
        group.groupName = url
        return LiveLineResult(
            groups = listOf(group),
            updateLineKv = true,
            epgUrl = epg,
            liveWebHeader = liveHeader,
            connectTimeoutIndex = timeoutIndex,
            spiderSpec = spiderSpec,
        )
    }

    private fun failedLiveLine(): LiveLineResult = LiveLineResult(
        groups = emptyList(),
        updateLineKv = true,
        epgUrl = "",
        liveWebHeader = null,
        connectTimeoutIndex = null,
        spiderSpec = null,
    )

    private fun findProxyUrl(livesOBJ: JsonObject): String? {
        for (entry in livesOBJ.entrySet()) {
            val value = entry.value
            if (value != null && value.isJsonPrimitive) {
                val text = value.asString
                val index = text.indexOf("proxy://")
                if (index >= 0) return text.substring(index)
            }
        }
        return null
    }

    private fun liveExt(livesOBJ: JsonObject): String {
        if (livesOBJ.has("ext") && (livesOBJ.get("ext").isJsonObject || livesOBJ.get("ext").isJsonArray)) {
            return livesOBJ.get("ext").toString()
        }
        return ConfigDefaults.safeJsonString(livesOBJ, "ext", "")
    }

    private fun isLiveSpiderApi(api: String): Boolean = api.contains(".py") || api.contains(".js")

    private fun encodeBase64Url(value: ByteArray): String = Base64.getUrlEncoder().encodeToString(value)

    private fun decodeBase64(value: String): ByteArray {
        val normalized = value.trim { it <= ' ' }.replace('-', '+').replace('_', '/')
        val padded = when (normalized.length % 4) {
            2 -> normalized + "=="
            3 -> normalized + "="
            else -> normalized
        }
        return Base64.getMimeDecoder().decode(padded)
    }

    private fun queryParameter(url: String, name: String): String? {
        val q = url.indexOf('?')
        if (q < 0) return null
        val hashIndex = url.indexOf('#', q)
        val end = if (hashIndex < 0) url.length else hashIndex
        val query = url.substring(q + 1, end)
        if (query.isEmpty()) return null
        for (part in query.split('&')) {
            val eq = part.indexOf('=')
            val rawKey = if (eq >= 0) part.substring(0, eq) else part
            if (decodeQueryComponent(rawKey) == name) {
                return if (eq >= 0) decodeQueryComponent(part.substring(eq + 1)) else ""
            }
        }
        return null
    }

    private fun replaceQueryParameter(url: String, name: String, value: String): String {
        val q = url.indexOf('?')
        if (q < 0) return url
        val hashIndex = url.indexOf('#', q)
        val end = if (hashIndex < 0) url.length else hashIndex
        val query = url.substring(q + 1, end)
        val parts = query.split('&')
        var replaced = false
        val rebuilt = parts.joinToString("&") { part ->
            val eq = part.indexOf('=')
            val rawKey = if (eq >= 0) part.substring(0, eq) else part
            if (!replaced && decodeQueryComponent(rawKey) == name) {
                replaced = true
                val prefix = if (eq >= 0) part.substring(0, eq + 1) else "$part="
                prefix + value
            } else {
                part
            }
        }
        return url.substring(0, q + 1) + rebuilt + url.substring(end)
    }

    private fun decodeQueryComponent(value: String): String {
        return try {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        } catch (th: Throwable) {
            value
        }
    }

    private fun copyParseBean(source: ParseBean, isDefault: Boolean): ParseBean {
        val copy = ParseBean()
        copy.name = source.name
        copy.url = source.url
        copy.ext = source.ext
        copy.type = source.type
        copy.isDefault = isDefault
        return copy
    }

    private fun markDefaultAt(parses: List<ParseBean>, targetIndex: Int): Pair<List<ParseBean>, ParseBean?> {
        val next = ArrayList<ParseBean>(parses.size)
        for (i in parses.indices) {
            val pb = parses[i]
            next.add(if (i == targetIndex || pb.isDefault) copyParseBean(pb, i == targetIndex) else pb)
        }
        return Pair(Collections.unmodifiableList(next), next.getOrNull(targetIndex))
    }

    private fun resolveRelative(baseUri: String, referenceUri: String): String {
        baseUri.toHttpUrlOrNull()?.resolve(referenceUri)?.let { return it.toString() }
        return try {
            java.net.URI(baseUri).resolve(referenceUri).toString()
        } catch (th: Throwable) {
            baseUri
        }
    }

    class ConfigUrl(@JvmField val url: String, @JvmField val key: String?)

    class LiveSpiderSpec(@JvmField val api: String, @JvmField val jarUrl: String, @JvmField val ext: String)

    class LiveLineResult internal constructor(
        groups: List<LiveChannelGroup>,
        @JvmField val updateLineKv: Boolean,
        @JvmField val epgUrl: String,
        liveWebHeader: Map<String, String>?,
        @JvmField val connectTimeoutIndex: Int?,
        @JvmField val spiderSpec: LiveSpiderSpec?,
    ) {
        @JvmField
        val groups: List<LiveChannelGroup> = Collections.unmodifiableList(ArrayList(groups))

        @JvmField
        val liveWebHeader: Map<String, String>? = liveWebHeader?.let { Collections.unmodifiableMap(LinkedHashMap(it)) }
    }

    class LiveParseResult internal constructor(
        @JvmField val liveSpider: String?,
        liveHosts: Map<String, String>,
        liveGroups: List<LiveChannelGroup>,
        @JvmField val livesGroupList: JsonArray?,
        liveSettingItems5: List<LiveSettingItem>,
        @JvmField val updateLineKv: Boolean,
        @JvmField val epgUrl: String,
        liveWebHeader: Map<String, String>?,
        @JvmField val connectTimeoutIndex: Int?,
        @JvmField val spiderSpec: LiveSpiderSpec?,
        @JvmField val isText: Boolean = false,
    ) {
        @JvmField
        val liveHosts: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(liveHosts))

        @JvmField
        val liveGroups: List<LiveChannelGroup> = Collections.unmodifiableList(ArrayList(liveGroups))

        @JvmField
        val liveSettingItems5: List<LiveSettingItem> = Collections.unmodifiableList(ArrayList(liveSettingItems5))

        @JvmField
        val liveWebHeader: Map<String, String>? = liveWebHeader?.let { Collections.unmodifiableMap(LinkedHashMap(it)) }
    }

    class VodParseResult internal constructor(
        @JvmField val sourceJson: JsonObject,
        sources: Map<String, SourceBean>,
        parseBeans: List<ParseBean>,
        @JvmField val spider: String,
        @JvmField val jarCache: String,
        @JvmField val danmaku: String,
        vipParseFlags: List<String>,
        vodHosts: Map<String, String>,
        proxyRules: List<ProxyRule>?,
        @JvmField val embeddedLive: LiveParseResult?,
    ) {
        @JvmField
        val sources: Map<String, SourceBean> = Collections.unmodifiableMap(LinkedHashMap(sources))

        @JvmField
        val parseBeans: List<ParseBean> = Collections.unmodifiableList(ArrayList(parseBeans))

        @JvmField
        val vipParseFlags: List<String> = Collections.unmodifiableList(ArrayList(vipParseFlags))

        @JvmField
        val vodHosts: Map<String, String> = Collections.unmodifiableMap(LinkedHashMap(vodHosts))

        @JvmField
        val proxyRules: List<ProxyRule>? = proxyRules?.let { Collections.unmodifiableList(ArrayList(it)) }
    }
}
