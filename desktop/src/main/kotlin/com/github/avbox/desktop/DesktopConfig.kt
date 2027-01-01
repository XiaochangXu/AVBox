package com.github.avbox.desktop

import com.github.avbox.desktop.node.DesktopNodeArtifacts
import com.github.avbox.desktop.node.DesktopNodeMarks
import com.github.avbox.osc.api.ConfigParser
import com.github.avbox.osc.bean.ParseBean
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.AES
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.ConfigDefaults
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.net.Http
import com.github.avbox.osc.ui.page.SUBSCRIBE_SPLIT
import com.github.avbox.osc.ui.page.parseSubscribe
import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.io.File
import java.net.URI
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

sealed class ConfigImport {
    class Ready(val config: DesktopConfig, val note: String? = null) : ConfigImport()
    class Failed(val reason: String) : ConfigImport()
}

internal data class RefreshCandidate(val target: String, val body: String, val generation: Long)

internal sealed interface RefreshFetch {
    data class Ready(val candidate: RefreshCandidate) : RefreshFetch
    data object Retry : RefreshFetch
    data object Stop : RefreshFetch
}

class DesktopConfig(
    val sources: List<SourceBean>,
    val homeKey: String?,
    val label: String,
    val spider: String = "",
    val parses: List<ParseBean> = emptyList(),
    val flags: List<String> = emptyList(),
    val danmaku: String = "",
) {

    private val byKey: Map<String, SourceBean> = sources.associateBy { it.key.orEmpty() }

    val isEmpty: Boolean get() = sources.isEmpty()

    fun source(key: String?): SourceBean? = if (key == null) null else byKey[key]

    fun homeSourceBean(): SourceBean? {
        source(homeKey)?.let { return it }
        return sources.firstOrNull { !it.isHidden() } ?: sources.firstOrNull()
    }

    fun withHomeKey(key: String?): DesktopConfig =
        DesktopConfig(sources, key, label, spider, parses, flags, danmaku)

    companion object {

        val EMPTY = DesktopConfig(emptyList(), null, "")

        // 部分源把配置 base64 追加在图片后面：<图片字节><8 位随机串>**<base64 JSON>
        private val PACKED_MARKER = Regex("[A-Za-z0-9]{8}\\*\\*")

        private val WHITESPACE = Regex("\\s+")

        internal fun unpackPacked(text: String): String {
            if (text.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("{")) return text
            decodeImageCarrier(text)?.let { return it }
            decodeCipherCarrier(text)?.let { return it }
            return text
        }

        private fun decodeImageCarrier(text: String): String? {
            val marker = PACKED_MARKER.find(text) ?: return null
            return try {
                val payload = text.substring(marker.range.last + 1)
                String(Base64.getMimeDecoder().decode(payload), Charsets.UTF_8)
            } catch (th: Throwable) {
                AppLog.e(TAG, "packed config decode failed", th)
                null
            }
        }

        // 2423 开头：$# + key + #$ + hex(AES-CBC 密文) + 13 字符 iv，与安卓 FindResult 一致
        private fun decodeCipherCarrier(text: String): String? {
            val content = WHITESPACE.replace(text, "")
            if (!content.startsWith("2423")) return null
            val dataMark = content.indexOf("2324")
            if (dataMark < 0 || content.length <= 26) return null
            return try {
                val data = content.substring(dataMark + 4, content.length - 26)
                val raw = String(AES.toBytes(content), Charsets.ISO_8859_1)
                val keyStart = raw.indexOf("\$#")
                val keyEnd = raw.indexOf("#\$")
                if (keyStart < 0 || keyEnd <= keyStart) return null
                val key = AES.rightPadding(raw.substring(keyStart + 2, keyEnd), "0", 16)
                val iv = AES.rightPadding(raw.substring(raw.length - 13), "0", 16)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(key.toByteArray(Charsets.UTF_8), "AES"),
                    IvParameterSpec(iv.toByteArray(Charsets.UTF_8)),
                )
                String(cipher.doFinal(AES.toBytes(data)), Charsets.UTF_8)
            } catch (th: Throwable) {
                AppLog.e(TAG, "encrypted config decode failed", th)
                null
            }
        }

        fun parse(text: String, label: String, preferredHomeKey: String? = null): DesktopConfig? {
            val json = ConfigParser.trimJsonObject(unpackPacked(text))
            if (json.isEmpty()) {
                AppLog.e(TAG, "config body empty", null)
                return null
            }
            val infoJson = try {
                Gson().fromJson(json, JsonObject::class.java)
            } catch (th: Throwable) {
                AppLog.i("$TAG config json invalid: " + th.message.orEmpty().lineSequence().firstOrNull().orEmpty())
                null
            } ?: return null
            val sites = infoJson.get("sites") ?: run {
                AppLog.e(TAG, "config has no sites", null)
                return null
            }
            if (!sites.isJsonArray) {
                AppLog.e(TAG, "config sites is not array", null)
                return null
            }
            val beans = ConfigParser.parseSites(infoJson)
            if (beans.isEmpty()) {
                AppLog.e(TAG, "config sites empty", null)
                return null
            }
            val home = when {
                preferredHomeKey != null && beans.any { it.key == preferredHomeKey } -> preferredHomeKey
                else -> null
            }
            val spider = ConfigDefaults.safeJsonString(infoJson, "spider", "")
            return DesktopConfig(
                sources = beans,
                homeKey = home,
                label = label,
                spider = spider,
                parses = ConfigParser.parseParseBeans(infoJson),
                flags = ConfigParser.parseFlags(infoJson),
                danmaku = ConfigDefaults.safeJsonString(infoJson, "danmaku", ""),
            )
        }

        private const val TAG = "DesktopConfig"
    }
}

object DesktopConfigStore {

    private const val TAG = "DesktopConfig"

    private const val KEY_JSON = "desktop_vod_config_json"

    private const val KEY_LABEL = "desktop_vod_config_label"

    private const val KEY_HOME = "desktop_home_key"

    private const val KEY_SEARCH_SITES = "desktop_search_sites"

    private const val KEY_EXACT_MATCH = "desktop_search_exact_match"

    private const val LEGACY_KEY_NODE_STAMP = "desktop_node_catalog_stamp"

    private const val SEARCH_KEYS_NONE = "-"

    private const val NOT_NODE_SERVER = "exited before listening"

    private const val CLIENT_JS_UNUSABLE =
        "该 js 既不是 node 服务端，也无法作为客户端 js 运行（可能依赖特定 App 的运行时）"

    private const val CONTENT_PEEK = 64

    private const val NODE_CATALOG_MISSING = "读不到该 js 源的站点列表：需要内置 node 运行时，且源需为 node 服务端型"

    private const val NODE_CATALOG_EMPTY = "该 js 源没有返回可用站点"

    private const val NODE_CATALOG_LOCAL_MISSING =
        "读不到本地 bundle 的站点列表：需要内置 node 运行时，且目录需含 index.js"

    private const val NODE_CATALOG_LOCAL_RETRY = "读取本地 bundle 的站点列表失败（可能超时），请重试"

    private const val NODE_CATALOG_RETRY = "读取该 js 源的站点列表失败（可能超时），请重试"

    private const val LOCAL_BUNDLE_INVALID = "该本地目录不是 node bundle：缺少 index.js"

    private const val LOCAL_BUNDLE_UNUSABLE =
        "本地 bundle 校验或启动失败：请检查 index.js 与 index.js.md5 是否一致"

    private const val PORT_TIMEOUT_MARK = "did not report a port"

    private const val LOCAL_JS_NOT_BUNDLE = "本地 js 只支持 node bundle 目录（index.js + index.config.js）"

    private const val LOCAL_INDEX_CONFIG = "index.config.js"

    private const val LOCAL_INDEX_JS = "index.js"

    private const val LOCAL_INDEX_MD5 = "index.js.md5"

    private const val IMPORT_DEDUPE_MS = 5_000L

    private val importLock = Any()

    private var configGeneration: Long = 0L

    private var lastImportTarget: String = ""

    private var lastImportAt: Long = 0L

    private var lastImport: ConfigImport? = null

    @Volatile
    var siteCatalogProvider: ((String) -> String?)? = null

    @Volatile
    var clientJsVerifier: ((String, String) -> Boolean)? = null

    @Volatile
    var siteEntryDropper: ((String) -> Unit)? = null

    @Volatile
    private var current: DesktopConfig = DesktopConfig.EMPTY

    fun current(): DesktopConfig = current

    fun loadFromKv(): DesktopConfig = synchronized(importLock) {
        if (KV.contains(LEGACY_KEY_NODE_STAMP)) KV.delete(LEGACY_KEY_NODE_STAMP)
        val json = KV.get(KEY_JSON, "")
        val label = KV.get(KEY_LABEL, "")
        current = if (json.isEmpty()) {
            DesktopConfig.EMPTY
        } else {
            DesktopConfig.parse(json, label, KV.get(KEY_HOME, "")) ?: DesktopConfig.EMPTY
        }
        configGeneration++
        if (json.isNotEmpty() && label.isNotEmpty() && KV.get(KVKeys.API_URL, "").isEmpty()) {
            KV.put(KVKeys.API_URL, label)
        }
        rememberSubscribe(label)
        current
    }

    fun importFromText(text: String, label: String, name: String = ""): DesktopConfig? = synchronized(importLock) {
        val parsed = DesktopConfig.parse(text, label, KV.get(KEY_HOME, "")) ?: return@synchronized null
        writeConfigLocked(parsed, text, label)
        rememberSubscribe(if (name.isBlank()) label else name + SUBSCRIBE_SPLIT + label)
        AppLog.i("desktop config imported: ${parsed.sources.size} sites")
        parsed
    }

    fun importFromOrigin(origin: String, name: String = ""): DesktopConfig? = when (val result = importChecked(origin, name)) {
        is ConfigImport.Ready -> result.config
        is ConfigImport.Failed -> null
    }

    fun importChecked(origin: String, name: String = ""): ConfigImport = synchronized(importLock) {
        val target = origin.trim()
        val cached = lastImport
        if (cached is ConfigImport.Ready && target == lastImportTarget && cached.config === current &&
            System.currentTimeMillis() - lastImportAt < IMPORT_DEDUPE_MS
        ) {
            return@synchronized cached
        }
        val result = importLocked(target, name)
        lastImportTarget = target
        lastImportAt = System.currentTimeMillis()
        lastImport = result
        result
    }

    internal fun fetchAutoRefreshCandidate(): RefreshFetch {
        val (target, generation) = activeRefreshSnapshot() ?: return RefreshFetch.Stop
        return when {
            isRemoteNodeSubscribe(target) -> fetchNodeCatalogRefresh(target, generation)
            autoRefreshable(target) -> fetchJsonRefresh(target, generation)
            else -> {
                AppLog.d(TAG, "config auto refresh skipped: " + maskTarget(target))
                RefreshFetch.Stop
            }
        }
    }

    private fun fetchJsonRefresh(target: String, generation: Long): RefreshFetch {
        val fetched = fetch(target) ?: return RefreshFetch.Retry
        val body = DesktopConfig.unpackPacked(fetched.text)
        return RefreshFetch.Ready(RefreshCandidate(target, body, generation))
    }

    private fun fetchNodeCatalogRefresh(target: String, generation: Long): RefreshFetch {
        val provider = siteCatalogProvider
        if (provider == null) {
            AppLog.e(TAG, "node catalog refresh provider missing: " + maskTarget(target), null)
            return RefreshFetch.Retry
        }
        val catalog = try {
            provider(target)
        } catch (th: Throwable) {
            if (th is CancellationException) throw th
            val message = th.message.orEmpty()
            AppLog.e(TAG, "node catalog refresh failed: " + maskTarget(target) + " -> " + message, th)
            return if (message.contains(NOT_NODE_SERVER)) RefreshFetch.Stop else RefreshFetch.Retry
        }
        if (catalog.isNullOrBlank()) {
            AppLog.e(TAG, "node catalog refresh empty: " + maskTarget(target), null)
            return RefreshFetch.Retry
        }
        val body = DesktopSourceConfig.sitesFromCatalog(target, catalog)
        if (body == null) {
            AppLog.e(TAG, "node catalog refresh invalid sites: " + maskTarget(target), null)
            return RefreshFetch.Retry
        }
        return RefreshFetch.Ready(RefreshCandidate(target, body, generation))
    }

    internal fun autoRefreshable(target: String): Boolean {
        val text = target.trim()
        if (!text.startsWith("http://") && !text.startsWith("https://")) return false
        if (DesktopSourceSupport.hasPySuffix(text)) return false
        return DesktopNodeArtifacts.resolve(text.substringBefore('#').substringBefore('?')) == null
    }

    internal fun applyRefreshed(candidate: RefreshCandidate): Boolean = synchronized(importLock) {
        if (current.isEmpty) return@synchronized false
        if (activeSubscribe() != candidate.target) {
            AppLog.d(TAG, "config auto refresh dropped: " + maskTarget(candidate.target))
            return@synchronized false
        }
        if (candidate.generation != configGeneration) {
            AppLog.i("$TAG config auto refresh stale: " + maskTarget(candidate.target))
            return@synchronized false
        }
        if (sameContent(candidate.body, KV.get(KEY_JSON, ""))) return@synchronized false
        val parsed = DesktopConfig.parse(candidate.body, candidate.target, KV.get(KEY_HOME, ""))
            ?: return@synchronized false
        writeConfigLocked(parsed, candidate.body, candidate.target)
        AppLog.i("desktop config auto refreshed: " + parsed.sources.size + " sites")
        true
    }

    private fun activeRefreshSnapshot(): Pair<String, Long>? = synchronized(importLock) {
        if (current.isEmpty) null else activeSubscribe() to configGeneration
    }

    private fun isRemoteNodeSubscribe(target: String): Boolean {
        val text = target.trim()
        if (!text.startsWith("http://") && !text.startsWith("https://")) return false
        if (DesktopSourceSupport.spiderKind(text) != DesktopSpiderKind.Node) return false
        return DesktopNodeArtifacts.resolve(text.substringBefore('#').substringBefore('?'))?.localDir == null
    }

    private fun sameContent(a: String, b: String): Boolean {
        if (a == b) return true
        val parsedA = runCatching { JsonParser.parseString(a) }.getOrNull()
        val parsedB = runCatching { JsonParser.parseString(b) }.getOrNull()
        if (parsedA != null && parsedB != null && parsedA.isJsonObject && parsedB.isJsonObject) {
            return parsedA == parsedB
        }
        return false
    }

    private fun maskTarget(url: String): String {
        val cut = url.indexOfAny(charArrayOf('?', '#'))
        return DesktopNodeArtifacts.maskUrl(if (cut < 0) url else url.substring(0, cut))
    }

    private fun importLocked(target: String, name: String): ConfigImport {
        if (target.isEmpty()) return ConfigImport.Failed("链接为空")
        val remote = target.startsWith("http://") || target.startsWith("https://")
        if (!remote && DesktopNodeArtifacts.looksLocal(target)) {
            if (DesktopNodeArtifacts.localDirectory(target) != null) {
                if (target.contains('#')) return ConfigImport.Failed("本地路径不能包含 #：" + target)
                return importNodeCatalog(target, name)
            }
            val file = DesktopNodeArtifacts.localFileOf(target)
            val parent = file?.parentFile
            if (file != null && file.isFile && file.name.equals(LOCAL_INDEX_CONFIG, ignoreCase = true) &&
                parent != null && File(parent, LOCAL_INDEX_JS).isFile
            ) {
                return ConfigImport.Failed("请选择同目录的 index.js，或直接填目录：" + parent.absolutePath)
            }
            if (file != null && file.isFile && file.name.lowercase().endsWith(".js")) {
                return ConfigImport.Failed(LOCAL_JS_NOT_BUNDLE)
            }
            if (file != null && file.isDirectory &&
                (File(file, LOCAL_INDEX_CONFIG).isFile || File(file, LOCAL_INDEX_MD5).isFile)
            ) {
                return ConfigImport.Failed(LOCAL_BUNDLE_INVALID)
            }
        }
        if (remote) {
            when (DesktopSourceSupport.spiderKind(target)) {
                DesktopSpiderKind.Py -> DesktopSourceConfig.singleSite(target, name)?.let { body ->
                    return applyConfigLocked(body, target, name) { "单站源配置无效" }
                }
                DesktopSpiderKind.Node -> return importNodeCatalog(target, name)
                DesktopSpiderKind.None -> Unit
            }
        }
        val fetchTarget = DesktopLocalSource.packPyTarget(target)
            ?: DesktopLocalSource.existingPyPack(target)
            ?: target
        val fetched = fetch(fetchTarget)
            ?: return ConfigImport.Failed(
                if (target.startsWith("http")) {
                    "拉取失败，检查网络或链接是否正确"
                } else {
                    "本地源文件不存在，且没有可用副本"
                },
            )
        val body = DesktopConfig.unpackPacked(fetched.text)
        return applyConfigLocked(body, target, name) { failureReason(fetched) }
    }

    private fun importNodeCatalog(target: String, name: String): ConfigImport {
        val provider = siteCatalogProvider ?: return ConfigImport.Failed(NODE_CATALOG_MISSING)
        val localTarget = DesktopNodeArtifacts.looksLocal(target)
        val missing = if (localTarget) NODE_CATALOG_LOCAL_MISSING else NODE_CATALOG_MISSING
        val catalog = try {
            provider(target)
        } catch (th: Throwable) {
            val message = th.message.orEmpty()
            if (message.contains(DesktopNodeMarks.RUNTIME_MISSING)) return ConfigImport.Failed(missing)
            if (message.contains(NOT_NODE_SERVER)) {
                if (localTarget) {
                    siteEntryDropper?.invoke(target)
                    AppLog.e(TAG, "local bundle exited: " + maskTarget(target) + " -> " + message, null)
                    return ConfigImport.Failed(LOCAL_BUNDLE_UNUSABLE)
                }
                AppLog.i("desktop js import falls back to client js: " + maskTarget(target))
                val key = DesktopSourceConfig.keyOfClientJs(target)
                val verifier = clientJsVerifier
                if (verifier != null && !verifier(target, key)) {
                    return ConfigImport.Failed(CLIENT_JS_UNUSABLE)
                }
                return applyConfigLocked(DesktopSourceConfig.clientJsSite(target, name), target, name) { NODE_CATALOG_EMPTY }
            }
            if (localTarget) siteEntryDropper?.invoke(target)
            val reason = when {
                localTarget && message.startsWith("node source unavailable") -> LOCAL_BUNDLE_UNUSABLE
                message.contains(PORT_TIMEOUT_MARK) -> if (localTarget) NODE_CATALOG_LOCAL_RETRY else NODE_CATALOG_RETRY
                else -> message
            }
            return ConfigImport.Failed(reason.takeIf { it.isNotBlank() } ?: missing)
        } ?: run {
            return ConfigImport.Failed(if (localTarget) NODE_CATALOG_LOCAL_RETRY else NODE_CATALOG_RETRY)
        }
        val body = DesktopSourceConfig.sitesFromCatalog(target, catalog)
            ?: return ConfigImport.Failed(NODE_CATALOG_EMPTY)
        return applyConfigLocked(body, target, name) { NODE_CATALOG_EMPTY }
    }

    private fun applyConfigLocked(body: String, target: String, name: String, reason: () -> String): ConfigImport {
        val parsed = DesktopConfig.parse(body, target, KV.get(KEY_HOME, ""))
            ?: return ConfigImport.Failed(reason().also { rejected ->
                AppLog.i("desktop config rejected: " + maskTarget(target) + " -> " + rejected)
            })
        writeConfigLocked(parsed, body, target)
        rememberSubscribe(if (name.isBlank()) target else name + SUBSCRIBE_SPLIT + target)
        AppLog.i("desktop config imported: ${parsed.sources.size} sites")
        val note = if (DesktopSourceSupport.usableCount(parsed.sources) == 0) {
            DesktopSourceSupport.NO_USABLE_SOURCE
        } else {
            null
        }
        return ConfigImport.Ready(parsed, note)
    }

    private fun writeConfigLocked(parsed: DesktopConfig, body: String, label: String) {
        current = parsed
        configGeneration++
        KV.put(KEY_JSON, body)
        if (KV.get(KEY_LABEL, "") != label) KV.put(KEY_LABEL, label)
        if (KV.get(KVKeys.API_URL, "") != label) KV.put(KVKeys.API_URL, label)
    }

    fun subscribes(): List<String> = KV.get(KVKeys.SUBSCRIBE_LIST, arrayListOf<String>())

    fun activeSubscribe(): String = KV.get(KEY_LABEL, "")

    fun addSubscribe(name: String, url: String): List<String> {
        val target = url.trim()
        if (target.isEmpty()) return subscribes()
        return upsertSubscribe(name, target, target)
    }

    fun renameSubscribe(originalUrl: String, name: String, url: String): List<String> {
        val target = url.trim()
        if (target.isEmpty()) return subscribes()
        return upsertSubscribe(name, target, originalUrl)
    }

    fun removeSubscribe(url: String): List<String> {
        val list = subscribes().toMutableList()
        list.removeAll { parseSubscribe(it).url == url }
        KV.put(KVKeys.SUBSCRIBE_LIST, ArrayList(list))
        return list
    }

    private fun upsertSubscribe(name: String, url: String, originalUrl: String): List<String> {
        val value = (name.ifBlank { url }) + SUBSCRIBE_SPLIT + url
        val list = subscribes().toMutableList()
        val index = list.indexOfFirst { parseSubscribe(it).url == originalUrl }
        if (index >= 0) list[index] = value else list.add(value)
        list.removeAll { it != value && parseSubscribe(it).url == url }
        KV.put(KVKeys.SUBSCRIBE_LIST, ArrayList(list))
        return list
    }

    fun switchSubscribe(url: String): DesktopConfig? = importFromOrigin(url)

    private fun rememberSubscribe(entry: String) {
        if (entry.isEmpty()) return
        val url = parseSubscribe(entry).url
        if (url.isEmpty()) return
        val list = KV.get(KVKeys.SUBSCRIBE_LIST, arrayListOf<String>()).toMutableList()
        if (list.any { parseSubscribe(it).url == url }) return
        list.add(entry)
        KV.put(KVKeys.SUBSCRIBE_LIST, ArrayList(list))
    }

    fun selectHome(key: String?) {
        KV.put(KEY_HOME, key.orEmpty())
        current = current.withHomeKey(key)
    }

    fun searchKeys(config: DesktopConfig = current): Set<String> {
        val stored = KV.get(KEY_SEARCH_SITES, "")
        val available = config.sources.mapNotNull { it.key }.toSet()
        val result = when {
            stored.isEmpty() -> available
            stored == SEARCH_KEYS_NONE -> emptySet()
            else -> {
                val matched = stored.split(",").filter { it.isNotEmpty() }.toSet().intersect(available)
                if (matched.isEmpty()) available else matched
            }
        }
        AppLog.i("echo-search-keys: stored=[$stored] available=$available result=$result")
        return result
    }

    fun setSearchKeys(keys: Set<String>) {
        KV.put(KEY_SEARCH_SITES, if (keys.isEmpty()) SEARCH_KEYS_NONE else keys.joinToString(","))
    }

    fun exactMatch(): Boolean = KV.get(KEY_EXACT_MATCH, false)

    fun setExactMatch(value: Boolean) {
        KV.put(KEY_EXACT_MATCH, value)
    }

    fun clear() = synchronized(importLock) {
        KV.delete(KEY_JSON)
        KV.delete(KEY_LABEL)
        KV.delete(KEY_HOME)
        KV.delete(KEY_SEARCH_SITES)
        KV.delete(KEY_EXACT_MATCH)
        KV.delete(KVKeys.API_URL)
        current = DesktopConfig.EMPTY
        configGeneration++
        lastImportTarget = ""
        lastImport = null
    }

    private class Fetched(val text: String, val contentType: String)

    private fun fetch(origin: String): Fetched? {
        val target = origin.trim()
        if (target.isEmpty()) return null
        return try {
            when {
                target.startsWith("http") -> Http.getSync(target).use { response ->
                    Fetched(response.body.string(), response.header("Content-Type").orEmpty())
                }
                target.startsWith("file://") -> Fetched(File(URI(target)).readText(Charsets.UTF_8), "file")
                else -> Fetched(File(target).readText(Charsets.UTF_8), "file")
            }
        } catch (th: Throwable) {
            AppLog.e(TAG, "config fetch failed: " + maskTarget(target), th)
            null
        }
    }

    private fun failureReason(fetched: Fetched): String {
        val type = fetched.contentType.lowercase()
        val text = fetched.text.trimStart()
        val head = text.take(CONTENT_PEEK)
        return when {
            text.isBlank() -> "返回内容为空"
            type.startsWith("image/") || head.startsWith("\uFFFD\uFFFD") -> "返回的是图片，不是订阅配置"
            type.contains("html") || head.startsWith("<") -> "返回的是网页，不是订阅配置"
            head.startsWith("#EXTM3U") || fetched.text.contains("#genre#") -> "这是直播源，不是点播订阅配置"
            else -> "不是有效的 TVBox 配置（缺少 sites）"
        }
    }
}
