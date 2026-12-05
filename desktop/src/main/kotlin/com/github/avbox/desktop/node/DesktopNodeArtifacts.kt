package com.github.avbox.desktop.node

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class DesktopNodeUrl(
    val jsUrl: String,
    val md5Url: String,
    val configUrl: String? = null,
    val configMd5Url: String? = null,
    val localDir: File? = null,
)

class DesktopNodeArtifacts(
    private val cacheRoot: File,
    private val fetcher: (String) -> ByteArray? = ::download,
) {

    fun directory(jsUrl: String): File = File(cacheRoot, digest("SHA-1", jsUrl.toByteArray(Charsets.UTF_8)))

    fun ensure(url: DesktopNodeUrl): File? {
        val local = url.localDir
        if (local != null) return ensureLocal(local)
        return ensureRemote(url)
    }

    fun ensureLocal(localDir: File): File? {
        val source = runCatching { localDir.canonicalFile }.getOrDefault(localDir.absoluteFile)
        val index = File(source, INDEX_FILE)
        if (!index.isFile) {
            AppLog.e(TAG, "local bundle missing index.js: " + source.absolutePath, null)
            return staleCopy(source)
        }
        val indexBytes = runCatching { index.readBytes() }.getOrNull()?.takeIf { it.size in 1..MAX_BYTES }
        if (indexBytes == null) {
            AppLog.e(TAG, "local bundle index.js unreadable or too large: " + source.absolutePath, null)
            return staleCopy(source)
        }
        val indexDigest = digest("MD5", indexBytes)
        val declaredIndex = readSidecar(source, INDEX_FILE + ".md5")
        if (declaredIndex != null && !declaredIndex.equals(indexDigest, ignoreCase = true)) {
            AppLog.e(
                TAG,
                "local bundle index.js md5 mismatch: " + source.absolutePath +
                    " expected=" + declaredIndex + " actual=" + indexDigest,
                null,
            )
            return staleCopy(source)
        }
        val configBytes = try {
            readLocalConfig(source)
        } catch (th: Throwable) {
            AppLog.e(TAG, "local bundle config rejected: " + source.absolutePath, th)
            return staleCopy(source)
        }
        val configDigest = configBytes?.let { digest("MD5", it) }.orEmpty()
        val version = composeVersion(indexDigest, configDigest.takeIf { it.isNotEmpty() })
        val dir = directory(source.absolutePath)
        dir.mkdirs()
        if (version.equals(rejectedVersion(dir), ignoreCase = true)) {
            AppLog.d(TAG, "local bundle rejected earlier, keep stale: " + source.absolutePath)
            return staleCopy(source)
        }
        val installed = File(dir, INDEX_FILE)
        val stamp = File(dir, STAMP_FILE)
        val current = if (stamp.isFile) runCatching { stamp.readText(Charsets.UTF_8).trim() }.getOrDefault("") else ""
        if (current.equals(version, ignoreCase = true) && installed.isFile && installed.length() > 0) {
            return installed
        }
        val installedBytes = runCatching { installed.readBytes() }.getOrNull()
        val staged = try {
            stageLocal(dir, indexBytes, configBytes)
        } catch (th: Throwable) {
            AppLog.e(TAG, "local bundle install failed: " + source.absolutePath, th)
            false
        }
        if (!staged) {
            File(dir, STAGING_DIR).deleteRecursively()
            restoreIndexIfMissing(dir)
            return installed.takeIf { installedBytes != null && it.isFile && it.length() > 0 }
        }
        try {
            commit(dir, version)
            val keepConfig = configBytes?.let { configName(it) }
            CONFIG_FILES.filter { it != keepConfig }.forEach { File(dir, it).delete() }
            if (configFile(dir) == null) File(dir, CONFIG_MISS).writeText("1", Charsets.UTF_8)
            stamp.writeText(version, Charsets.UTF_8)
        } catch (th: Throwable) {
            AppLog.e(TAG, "local bundle install failed: " + source.absolutePath, th)
            File(dir, STAGING_DIR).deleteRecursively()
            restoreIndexIfMissing(dir)
            return installed.takeIf { installedBytes != null && it.isFile && it.length() > 0 }
        }
        AppLog.i("local bundle installed: " + source.absolutePath + " bytes=" + indexBytes.size + " md5=" + version)
        return installed
    }

    private fun ensureRemote(url: DesktopNodeUrl): File? {
        val dir = directory(url.jsUrl)
        dir.mkdirs()
        val index = File(dir, INDEX_FILE)
        val stamp = File(dir, STAMP_FILE)
        val usable = index.isFile && index.length() > 0
        val remoteIndex = fetchStamp(url.md5Url)
        val remoteConfig = url.configMd5Url?.let { fetchStamp(it) }
        // 与 fongmi NodeBundle 对齐：index 与 config 两个指纹任一变化都视为新版本（config-only 更新也能拾取）
        val remote = remoteIndex?.let { composeVersion(it, remoteConfig) }
        val local = if (stamp.isFile) stamp.readText(Charsets.UTF_8).trim() else ""
        if (remote != null && remote.equals(rejectedVersion(dir), ignoreCase = true)) {
            AppLog.d(TAG, "node bundle rejected earlier, keep disabled: " + maskUrl(url.jsUrl))
            return index.takeIf { it.isFile && it.length() > 0 }
        }
        if (usable && (remote == null || remote.equals(local, ignoreCase = true))) {
            ensureConfig(url, dir, refresh = false)
            return index
        }
        val bytes = fetcher(url.jsUrl)?.takeIf { it.size in 1..MAX_BYTES }
        if (bytes == null) {
            AppLog.e(TAG, "node source download failed: " + maskUrl(url.jsUrl), null)
            return index.takeIf { it.isFile && it.length() > 0 }
        }
        val actual = digest("MD5", bytes)
        if (remoteIndex != null && !remoteIndex.equals(actual, ignoreCase = true)) {
            AppLog.e(TAG, "node source md5 mismatch: " + maskUrl(url.jsUrl) + " expected=" + remoteIndex + " actual=" + actual, null)
            return index.takeIf { it.isFile && it.length() > 0 }
        }
        val version = remote ?: actual
        val installed = try {
            stage(dir, url, bytes).also { if (it) commit(dir, version) }
        } catch (th: Throwable) {
            AppLog.e(TAG, "node bundle install failed: " + maskUrl(url.jsUrl), th)
            false
        }
        if (!installed) {
            File(dir, STAGING_DIR).deleteRecursively()
            restoreIndexIfMissing(dir)
            return index.takeIf { it.isFile && it.length() > 0 }
        }
        if (configFile(dir) == null) File(dir, CONFIG_MISS).writeText("1", Charsets.UTF_8)
        stamp.writeText(version, Charsets.UTF_8)
        AppLog.i("node source downloaded: " + maskUrl(url.jsUrl) + " bytes=" + bytes.size + " md5=" + version + " pending")
        return index
    }

    fun configFile(dir: File): File? = CONFIG_FILES.map { File(dir, it) }.firstOrNull { it.isFile }

    fun remove(url: DesktopNodeUrl): Boolean {
        val dir = directory(url.jsUrl)
        if (!dir.isDirectory) return false
        File(dir, INDEX_FILE).delete()
        File(dir, STAMP_FILE).delete()
        val removed = dir.deleteRecursively()
        AppLog.i("node cache removed: " + dir.name + " ok=" + removed)
        return removed
    }

    fun isPending(dir: File): Boolean = File(dir, PENDING_FILE).isFile

    /** 首次请求成功后才认账：清 pending 与上一版备份，坏包才有回滚余地。 */
    fun accept(dir: File): Boolean {
        if (!File(dir, PENDING_FILE).isFile) return false
        File(dir, PENDING_FILE).delete()
        File(dir, PREVIOUS_DIR).deleteRecursively()
        AppLog.i("node bundle accepted: " + dir.name)
        return true
    }

    /** 返回是否真的恢复了上一版；没有上一版时宁可不留脚本，并把坏包 md5 记下来避免反复下载。 */
    fun rollback(dir: File): Boolean {
        val pending = File(dir, PENDING_FILE)
        if (!pending.isFile) return false
        val version = runCatching { pending.readText(Charsets.UTF_8).trim() }.getOrDefault("")
        val previous = File(dir, PREVIOUS_DIR)
        val restorable = File(previous, INDEX_FILE).isFile
        if (restorable) {
            for (name in MANAGED_FILES) {
                val source = File(previous, name)
                val target = File(dir, name)
                if (source.isFile) {
                    target.delete()
                    if (!source.renameTo(target)) source.copyTo(target, overwrite = true)
                } else if (name != INDEX_FILE) {
                    target.delete()
                }
            }
            val stamp = File(previous, STAMP_FILE)
            if (stamp.isFile) stamp.copyTo(File(dir, STAMP_FILE), overwrite = true)
        } else {
            File(dir, INDEX_FILE).delete()
            File(dir, STAMP_FILE).delete()
        }
        previous.deleteRecursively()
        File(dir, STAGING_DIR).deleteRecursively()
        if (version.isNotEmpty()) File(dir, REJECTED_FILE).writeText(version, Charsets.UTF_8)
        pending.delete()
        AppLog.e(TAG, "node bundle rolled back: version=" + version + " restored=" + restorable, null)
        return restorable
    }

    /** 提交中途失败（文件被占用等）时把上一版搬回来，避免目录里没有可用脚本。 */
    private fun restoreIndexIfMissing(dir: File) {
        val index = File(dir, INDEX_FILE)
        if (index.isFile) return
        val backup = File(File(dir, PREVIOUS_DIR), INDEX_FILE)
        if (backup.isFile) runCatching { backup.copyTo(index, overwrite = true) }
    }

    private fun rejectedVersion(dir: File): String {
        val file = File(dir, REJECTED_FILE)
        if (!file.isFile) return ""
        return runCatching { file.readText(Charsets.UTF_8).trim() }.getOrDefault("")
    }

    private fun stage(dir: File, url: DesktopNodeUrl, bytes: ByteArray): Boolean {
        val staging = File(dir, STAGING_DIR)
        staging.deleteRecursively()
        if (!staging.mkdirs() && !staging.isDirectory) {
            AppLog.e(TAG, "node staging dir failed: " + maskUrl(url.jsUrl), null)
            return false
        }
        File(staging, INDEX_FILE).writeBytes(bytes)
        stageConfig(url, staging)
        return true
    }

    private fun stageConfig(url: DesktopNodeUrl, staging: File) {
        val configUrl = url.configUrl ?: return
        val bytes = fetcher(configUrl)?.takeIf { it.size in 1..MAX_CONFIG_BYTES } ?: return
        val expected = url.configMd5Url?.let { fetchStamp(it) }
        if (expected != null && !expected.equals(digest("MD5", bytes), ignoreCase = true)) {
            AppLog.e(TAG, "node source config md5 mismatch: " + maskUrl(configUrl), null)
            return
        }
        File(staging, configName(bytes)).writeBytes(bytes)
    }

    private fun commit(dir: File, version: String) {
        val previous = File(dir, PREVIOUS_DIR)
        // 上次提交中途中断会留下可用的 previous：不能被这次更新清掉，否则回滚能力就没了
        val hasBackup = File(previous, INDEX_FILE).isFile
        if (!hasBackup) previous.deleteRecursively()
        val hadActive = File(dir, INDEX_FILE).isFile
        if (hadActive && !hasBackup) {
            previous.mkdirs()
            for (name in MANAGED_FILES) {
                val file = File(dir, name)
                if (file.isFile) file.renameTo(File(previous, name))
            }
            val stamp = File(dir, STAMP_FILE)
            if (stamp.isFile) stamp.copyTo(File(previous, STAMP_FILE), overwrite = true)
        }
        val staging = File(dir, STAGING_DIR)
        for (name in MANAGED_FILES) {
            val staged = File(staging, name)
            if (!staged.isFile) continue
            val target = File(dir, name)
            target.delete()
            if (!staged.renameTo(target)) staged.copyTo(target, overwrite = true)
        }
        staging.deleteRecursively()
        File(dir, PENDING_FILE).writeText(version, Charsets.UTF_8)
        File(dir, REJECTED_FILE).delete()
        File(dir, CONFIG_MISS).delete()
    }

    private fun ensureConfig(url: DesktopNodeUrl, dir: File, refresh: Boolean) {
        val marker = File(dir, CONFIG_MISS)
        if (!refresh && (configFile(dir) != null || marker.isFile)) return
        val configUrl = url.configUrl ?: return
        val bytes = fetcher(configUrl)?.takeIf { it.size in 1..MAX_CONFIG_BYTES }
        if (bytes == null) {
            marker.writeText("1", Charsets.UTF_8)
            return
        }
        val expected = url.configMd5Url?.let { fetchStamp(it) }
        if (expected != null && !expected.equals(digest("MD5", bytes), ignoreCase = true)) {
            AppLog.e(TAG, "node source config md5 mismatch: " + maskUrl(configUrl), null)
            if (configFile(dir) == null) marker.writeText("1", Charsets.UTF_8)
            return
        }
        val target = File(dir, configName(bytes))
        writeAtomically(target, bytes)
        CONFIG_FILES.filter { it != target.name }.forEach { File(dir, it).delete() }
        marker.delete()
        AppLog.i("node source config downloaded: " + maskUrl(configUrl) + " bytes=" + bytes.size)
    }

    private fun configName(bytes: ByteArray): String =
        if (String(bytes, Charsets.UTF_8).trimStart().startsWith("{")) CONFIG_JSON else CONFIG_JS

    private fun staleCopy(source: File): File? {
        val installed = File(directory(source.absolutePath), INDEX_FILE)
        return installed.takeIf { it.isFile && it.length() > 0 }
    }

    private fun stageLocal(dir: File, indexBytes: ByteArray, configBytes: ByteArray?): Boolean {
        val staging = File(dir, STAGING_DIR)
        staging.deleteRecursively()
        if (!staging.mkdirs() && !staging.isDirectory) {
            AppLog.e(TAG, "local bundle staging dir failed: " + dir.absolutePath, null)
            return false
        }
        File(staging, INDEX_FILE).writeBytes(indexBytes)
        if (configBytes != null) File(staging, configName(configBytes)).writeBytes(configBytes)
        return true
    }

    private fun readLocalConfig(source: File): ByteArray? {
        val file = File(source, SOURCE_CONFIG_JS)
        if (!file.isFile) return null
        val bytes = runCatching { file.readBytes() }.getOrNull()?.takeIf { it.size in 1..MAX_CONFIG_BYTES }
        if (bytes == null) {
            AppLog.e(TAG, "local bundle config unreadable or too large: " + source.absolutePath, null)
            return null
        }
        val declared = readSidecar(source, SOURCE_CONFIG_JS + ".md5") ?: return bytes
        if (!declared.equals(digest("MD5", bytes), ignoreCase = true)) {
            throw IllegalStateException("local bundle config md5 mismatch: " + file.absolutePath)
        }
        return bytes
    }

    private fun readSidecar(source: File, name: String): String? {
        val file = File(source, name)
        if (!file.isFile) return null
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        val token = text.lineSequence().firstOrNull().orEmpty().trim().split(WHITESPACE).firstOrNull().orEmpty()
        return token.takeIf { MD5.matches(it) }
    }

    private fun fetchStamp(md5Url: String): String? = parseStamp(fetcher(md5Url))

    private fun writeAtomically(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    companion object {

        private const val TAG = "DesktopNodeArtifacts"

        private const val INDEX_FILE = "index.js"

        private const val STAMP_FILE = ".stamp"

        private const val CONFIG_JS = "config.js"

        private const val SOURCE_CONFIG_JS = "index.config.js"

        private const val CONFIG_JSON = "config.json"

        private val CONFIG_FILES = listOf(CONFIG_JS, CONFIG_JSON)

        private val MANAGED_FILES = listOf(INDEX_FILE) + CONFIG_FILES

        private const val STAGING_DIR = "staging"

        private const val PREVIOUS_DIR = "previous"

        private const val PENDING_FILE = ".pending"

        private const val REJECTED_FILE = ".rejected"

        private const val MAX_CONFIG_BYTES = 4L * 1024 * 1024

        private const val CONFIG_MISS = ".no-config"

        private const val MAX_BYTES = 64L * 1024 * 1024

        private const val CONNECT_TIMEOUT_SECONDS = 15L

        private const val READ_TIMEOUT_SECONDS = 60L

        private const val CALL_TIMEOUT_SECONDS = 180L

        private val MD5 = Regex("[0-9a-fA-F]{32}")

        private val WHITESPACE = Regex("\\s+")

        private val WINDOWS_ABSOLUTE = Regex("""^[A-Za-z]:[\\/]""")

        fun looksLocal(api: String): Boolean {
            val text = api.trim()
            if (text.isEmpty()) return false
            if (text.startsWith("file://", ignoreCase = true)) return true
            if (text.contains("://")) return false
            if (text.startsWith("node:", ignoreCase = true)) return false
            return text.startsWith("/") || WINDOWS_ABSOLUTE.find(text) != null || text.contains('\\')
        }

        fun localFileOf(api: String): File? {
            val text = api.trim()
            if (!looksLocal(text)) return null
            if (!text.startsWith("file://", ignoreCase = true)) return File(text)
            val raw = text.substring(7)
            val stripped = raw.removePrefix("/")
            if (WINDOWS_ABSOLUTE.find(stripped) != null) {
                return runCatching { File(decodePercent(stripped)) }.getOrNull()
            }
            if (raw.startsWith("/")) return runCatching { File(decodePercent(raw)) }.getOrNull()
            val unc = "\\\\" + decodePercent(raw).replace('/', '\\')
            return runCatching { File(unc) }.getOrNull()
        }

        private fun decodePercent(text: String): String =
            runCatching { URLDecoder.decode(text.replace("+", "%2B"), "UTF-8") }.getOrDefault(text)

        fun localDirectory(api: String): File? {
            val candidate = localFileOf(api) ?: return null
            val dir = when {
                candidate.isDirectory -> candidate
                candidate.isFile && candidate.name.equals(INDEX_FILE, ignoreCase = true) -> candidate.parentFile
                candidate.isFile && candidate.name.equals(INDEX_FILE + ".md5", ignoreCase = true) -> candidate.parentFile
                else -> null
            } ?: return null
            return dir.takeIf { File(it, INDEX_FILE).isFile }
        }

        fun resolve(api: String): DesktopNodeUrl? {
            val trimmed = api.trim()
            if (trimmed.isEmpty()) return null
            localDirectory(trimmed)?.let { dir ->
                val canonical = runCatching { dir.canonicalFile }.getOrDefault(dir.absoluteFile)
                return DesktopNodeUrl(canonical.absolutePath, "", localDir = canonical)
            }
            val queryIndex = trimmed.indexOf('?')
            val path = if (queryIndex >= 0) trimmed.substring(0, queryIndex) else trimmed
            val query = if (queryIndex >= 0) trimmed.substring(queryIndex) else ""
            val lower = path.lowercase()
            return when {
                lower.endsWith(".js.md5") -> {
                    val js = path.dropLast(4) + query
                    DesktopNodeUrl(js, trimmed, configUrlOf(js), configMd5Of(js))
                }
                lower.endsWith(".js") -> DesktopNodeUrl(trimmed, path + ".md5" + query, configUrlOf(trimmed), configMd5Of(trimmed))
                else -> null
            }
        }

        fun configUrlOf(jsUrl: String): String? {
            val queryIndex = jsUrl.indexOf('?')
            val path = if (queryIndex >= 0) jsUrl.substring(0, queryIndex) else jsUrl
            val query = if (queryIndex >= 0) jsUrl.substring(queryIndex) else ""
            if (!path.lowercase().endsWith(".js")) return null
            return path.dropLast(3) + ".config.js" + query
        }

        fun configMd5Of(jsUrl: String): String? {
            val config = configUrlOf(jsUrl) ?: return null
            val queryIndex = config.indexOf('?')
            return if (queryIndex < 0) config + ".md5" else config.substring(0, queryIndex) + ".md5" + config.substring(queryIndex)
        }

        private fun download(url: String): ByteArray? = try {
            downloadClient().newCall(requestFor(url)).execute().use { response ->
                if (response.isSuccessful) {
                    response.body.bytes()
                } else {
                    AppLog.e(TAG, "node fetch http " + response.code + ": " + maskUrl(url), null)
                    null
                }
            }
        } catch (th: Throwable) {
            AppLog.e(TAG, "node fetch failed: " + maskUrl(url), th)
            null
        }

        /** 启动节流用：直接拉远端 md5 指纹（不走实例 fetcher，便于宿主侧独立调用）。 */
        internal fun remoteStamp(md5Url: String): String? {
            if (md5Url.isEmpty()) return null
            return parseStamp(download(md5Url))
        }

        /** 节流用的远端复合版本：index md5 必选，config md5 可选；与 ensureRemote 落盘的 .stamp 同口径。 */
        internal fun remoteVersion(url: DesktopNodeUrl): String? {
            val index = remoteStamp(url.md5Url) ?: return null
            val config = url.configMd5Url?.let { remoteStamp(it) }
            return composeVersion(index, config)
        }

        internal fun composeVersion(indexMd5: String, configMd5: String?): String =
            if (configMd5.isNullOrEmpty()) indexMd5 else indexMd5 + ":" + configMd5

        internal fun parseStamp(bytes: ByteArray?): String? {
            if (bytes == null || bytes.isEmpty()) return null
            val text = String(bytes, Charsets.UTF_8).trim()
            val token = text.lineSequence().firstOrNull().orEmpty().trim().split(WHITESPACE).firstOrNull().orEmpty()
            return token.takeIf { MD5.matches(it) }
        }

        fun requestFor(url: String): Request {
            val parsed = url.toHttpUrlOrNull() ?: return Request.Builder().url(url).get().build()
            val user = parsed.username
            val password = parsed.password
            if (user.isEmpty() && password.isEmpty()) {
                return Request.Builder().url(parsed).get().build()
            }
            val clean = parsed.newBuilder().username("").password("").build()
            return Request.Builder()
                .url(clean)
                .get()
                .header("Authorization", Credentials.basic(user, password))
                .build()
        }

        fun maskUrl(url: String): String {
            val scheme = url.indexOf("://")
            if (scheme < 0) return url
            val rest = url.substring(scheme + 3)
            val at = rest.indexOf('@')
            if (at <= 0) return url
            val slash = rest.indexOf('/')
            if (slash in 0 until at) return url
            return url.substring(0, scheme + 3) + "***@" + rest.substring(at + 1)
        }

        private fun downloadClient(): OkHttpClient {
            val base = HttpClients.defaultClient ?: OkHttpClient()
            return base.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build()
        }

        private fun digest(algorithm: String, bytes: ByteArray): String =
            MessageDigest.getInstance(algorithm).digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
