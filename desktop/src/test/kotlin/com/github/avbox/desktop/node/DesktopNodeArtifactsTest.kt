package com.github.avbox.desktop.node

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class DesktopNodeArtifactsTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-node-artifacts-" + System.nanoTime())

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun md5(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun localBundle(name: String, index: String, config: String? = "module.exports = {}"): File {
        val dir = File(root, name)
        dir.mkdirs()
        File(dir, "index.js").writeText(index, Charsets.UTF_8)
        File(dir, "index.js.md5").writeText(md5(index), Charsets.UTF_8)
        if (config != null) {
            File(dir, "index.config.js").writeText(config, Charsets.UTF_8)
            File(dir, "index.config.js.md5").writeText(md5(config), Charsets.UTF_8)
        }
        return dir
    }

    private class FakeSource(val body: String, val stamp: String) {
        val calls = AtomicInteger()
        val payloads = ConcurrentHashMap<String, String>()

        fun fetch(url: String): ByteArray? {
            calls.incrementAndGet()
            return payloads[url]?.toByteArray(Charsets.UTF_8)
        }
    }

    @Test
    fun resolveAddsMd5SuffixForPlainJs() {
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js"))
        assertEquals("https://host/cat/index.js", url.jsUrl)
        assertEquals("https://host/cat/index.js.md5", url.md5Url)
    }

    @Test
    fun resolveStripsMd5SuffixForJsMd5() {
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js.md5"))
        assertEquals("https://host/cat/index.js", url.jsUrl)
        assertEquals("https://host/cat/index.js.md5", url.md5Url)
    }

    @Test
    fun resolveKeepsQueryString() {
        val plain = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js?token=1"))
        assertEquals("https://host/index.js?token=1", plain.jsUrl)
        assertEquals("https://host/index.js.md5?token=1", plain.md5Url)

        val stamped = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js.md5?token=1"))
        assertEquals("https://host/index.js?token=1", stamped.jsUrl)
        assertEquals("https://host/index.js.md5?token=1", stamped.md5Url)
    }

    @Test
    fun resolveDerivesConfigSibling() {
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/lmentor/index.js.md5"))
        assertEquals("https://host/lmentor/index.config.js", url.configUrl)
        assertEquals("https://host/lmentor/index.config.js", DesktopNodeArtifacts.configUrlOf("https://host/lmentor/index.js"))
        assertNull("非 js 没有父配置", DesktopNodeArtifacts.configUrlOf("https://host/spider.py"))
    }

    @Test
    fun downloadsConfigBesideBundle() {
        val artifacts = DesktopNodeArtifacts(root) { url ->
            when {
                url.endsWith(".config.js.md5") -> null
                url.endsWith(".md5") -> md5("console.log(1)").toByteArray()
                url.endsWith(".config.js") -> "module.exports = {}".toByteArray()
                url.endsWith(".js") -> "console.log(1)".toByteArray()
                else -> null
            }
        }
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/lmentor/index.js.md5"))
        val index = requireNotNull(artifacts.ensure(url))
        val config = artifacts.configFile(requireNotNull(index.parentFile))
        assertNotNull("必须把 index.config.js 存成 config.js", config)
        assertEquals("config.js", config?.name)
        assertTrue("配置内容必须是下载到的模块", config!!.readText(Charsets.UTF_8).contains("module.exports"))
    }

    @Test
    fun missingConfigLeavesNoConfigFile() {
        val artifacts = DesktopNodeArtifacts(root) { url ->
            when {
                url.endsWith(".md5") -> md5("console.log(1)").toByteArray()
                url.endsWith(".config.js") -> null
                else -> "console.log(1)".toByteArray()
            }
        }
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js.md5"))
        val index = requireNotNull(artifacts.ensure(url))
        assertNull("没有父配置时不得伪造", artifacts.configFile(requireNotNull(index.parentFile)))
    }

    @Test
    fun jsonConfigIsStoredAsJson() {
        val artifacts = DesktopNodeArtifacts(root) { url ->
            when {
                url.endsWith(".config.js.md5") -> null
                url.endsWith(".md5") -> md5("console.log(1)").toByteArray()
                url.endsWith(".config.js") -> "{\"a\":1}".toByteArray()
                url.endsWith(".js") -> "console.log(1)".toByteArray()
                else -> null
            }
        }
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js.md5"))
        val index = requireNotNull(artifacts.ensure(url))
        val config = artifacts.configFile(requireNotNull(index.parentFile))
        assertEquals("纯 JSON 配置必须以 .json 存储，require 才能解析", "config.json", config?.name)
    }

    @Test
    fun configMd5MatchIsAccepted() {
        val artifacts = DesktopNodeArtifacts(root) { url ->
            when {
                url.endsWith(".config.js.md5") -> md5("module.exports = {}").toByteArray()
                url.endsWith(".md5") -> md5("console.log(1)").toByteArray()
                url.endsWith(".config.js") -> "module.exports = {}".toByteArray()
                url.endsWith(".js") -> "console.log(1)".toByteArray()
                else -> null
            }
        }
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/lmentor/index.js.md5"))
        val index = requireNotNull(artifacts.ensure(url))
        assertNotNull("指纹一致时必须落盘", artifacts.configFile(requireNotNull(index.parentFile)))
    }

    @Test
    fun configMd5MismatchIsRejected() {
        val artifacts = DesktopNodeArtifacts(root) { url ->
            when {
                url.endsWith(".config.js.md5") -> md5("other").toByteArray()
                url.endsWith(".md5") -> md5("console.log(1)").toByteArray()
                url.endsWith(".config.js") -> "module.exports = {}".toByteArray()
                url.endsWith(".js") -> "console.log(1)".toByteArray()
                else -> null
            }
        }
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/lmentor/index.js.md5"))
        val index = requireNotNull(artifacts.ensure(url))
        assertNull("配置指纹不符时不得落盘", artifacts.configFile(requireNotNull(index.parentFile)))
    }

    @Test
    fun requestCarriesBasicAuthFromUrlUserInfo() {
        val request = DesktopNodeArtifacts.requestFor("https://user:pass@host/cat/index.js")
        assertEquals("URL 里的账号密码必须从请求地址里剥掉", "https://host/cat/index.js", request.url.toString())
        assertEquals(
            "缺少 Authorization 头",
            okhttp3.Credentials.basic("user", "pass"),
            request.header("Authorization"),
        )
    }

    @Test
    fun requestWithoutUserInfoHasNoAuthHeader() {
        val request = DesktopNodeArtifacts.requestFor("https://host/cat/index.js")
        assertNull(request.header("Authorization"))
        assertEquals("https://host/cat/index.js", request.url.toString())
    }

    @Test
    fun maskUrlHidesCredentials() {
        assertEquals("https://***@host/cat/index.js", DesktopNodeArtifacts.maskUrl("https://user:pass@host/cat/index.js"))
        assertEquals("https://host/cat/index.js", DesktopNodeArtifacts.maskUrl("https://host/cat/index.js"))
        assertEquals("https://host/a@b.js", DesktopNodeArtifacts.maskUrl("https://host/a@b.js"))
    }

    @Test
    fun resolveRejectsOtherApis() {
        assertNull(DesktopNodeArtifacts.resolve("https://host/spider.py"))
        assertNull(DesktopNodeArtifacts.resolve("csp_Config"))
        assertNull(DesktopNodeArtifacts.resolve(""))
    }

    @Test
    fun directoryIsStablePerUrl() {
        val artifacts = DesktopNodeArtifacts(root) { null }
        assertEquals(artifacts.directory("a"), artifacts.directory("a"))
        assertTrue(artifacts.directory("a") != artifacts.directory("b"))
    }

    @Test
    fun downloadsOnceAndReusesStamp() {
        val source = FakeSource(
            body = "console.log('spider')",
            stamp = md5("console.log('spider')"),
        )
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))

        val first = requireNotNull(artifacts.ensure(url))
        assertEquals(source.body, first.readText())
        assertEquals("首次要下载两个 md5、主体与探测父配置", 4, source.calls.get())

        val second = requireNotNull(artifacts.ensure(url))
        assertEquals(first, second)
        assertEquals("stamp 命中时只查两个 md5（缺配置已有标记不重试）", 6, source.calls.get())
    }

    @Test
    fun staleStampTriggersRedownload() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        requireNotNull(artifacts.ensure(url))

        source.payloads["https://host/index.js"] = "v2"
        source.payloads["https://host/index.js.md5"] = md5("v2")

        val updated = requireNotNull(artifacts.ensure(url))
        assertEquals("md5 变化必须重新下载", "v2", updated.readText())
    }

    @Test
    fun remoteConfigOnlyChangeRefreshesBundle() {
        val indexBody = "console.log('spider')"
        val indexMd5 = md5(indexBody)
        var configBody = "module.exports = {v:1}"
        val artifacts = DesktopNodeArtifacts(root) { url ->
            when {
                url.endsWith("index.config.js.md5") -> md5(configBody).toByteArray()
                url.endsWith("index.config.js") -> configBody.toByteArray()
                url.endsWith("index.js.md5") -> indexMd5.toByteArray()
                url.endsWith("index.js") -> indexBody.toByteArray()
                else -> null
            }
        }
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js.md5"))
        val first = requireNotNull(artifacts.ensure(url))
        val dir = requireNotNull(first.parentFile)
        assertEquals("module.exports = {v:1}", artifacts.configFile(dir)?.readText())
        val stamp1 = File(dir, ".stamp").readText().trim()
        assertTrue("版本戳必须含 config 指纹", stamp1.contains(":"))

        configBody = "module.exports = {v:2}"
        val second = requireNotNull(artifacts.ensure(url))
        assertEquals(
            "index 不变、仅 config 变化也必须拾取",
            "module.exports = {v:2}",
            artifacts.configFile(requireNotNull(second.parentFile))?.readText(),
        )
        assertEquals(indexBody, second.readText())
        assertNotEquals("config 变化必须推进版本戳", stamp1, File(dir, ".stamp").readText().trim())
    }

    @Test
    fun remoteUnchangedReusesWithoutRedownload() {
        val indexBody = "console.log('spider')"
        val configBody = "module.exports = {}"
        val source = FakeSource(indexBody, md5(indexBody))
        source.payloads["https://host/cat/index.js.md5"] = md5(indexBody)
        source.payloads["https://host/cat/index.js"] = indexBody
        source.payloads["https://host/cat/index.config.js.md5"] = md5(configBody)
        source.payloads["https://host/cat/index.config.js"] = configBody
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/cat/index.js.md5"))
        requireNotNull(artifacts.ensure(url))
        val before = source.calls.get()
        requireNotNull(artifacts.ensure(url))
        assertEquals("两个指纹都未变只查 md5，不得重下主体或配置", before + 2, source.calls.get())
    }

    @Test
    fun composeVersionCombinesIndexAndConfig() {
        assertEquals("idx", DesktopNodeArtifacts.composeVersion("idx", null))
        assertEquals("idx", DesktopNodeArtifacts.composeVersion("idx", ""))
        assertEquals("idx:cfg", DesktopNodeArtifacts.composeVersion("idx", "cfg"))
    }

    @Test
    fun md5MismatchKeepsPreviousCopy() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        requireNotNull(artifacts.ensure(url))

        source.payloads["https://host/index.js.md5"] = md5("other")
        source.payloads["https://host/index.js"] = "broken"

        val kept = requireNotNull(artifacts.ensure(url))
        assertEquals("校验失败的下载不得覆盖已有文件", "v1", kept.readText())
    }

    @Test
    fun downloadFailureKeepsPreviousCopy() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        requireNotNull(artifacts.ensure(url))

        source.payloads.remove("https://host/index.js")
        source.payloads["https://host/index.js.md5"] = md5("v2")

        val kept = artifacts.ensure(url)
        assertNotNull("已有副本在下载失败时必须保留", kept)
        assertEquals("v1", kept?.readText())
    }

    @Test
    fun missingMd5ReusesLocalCopyWithoutDownloading() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        requireNotNull(artifacts.ensure(url))
        val before = source.calls.get()

        source.payloads.remove("https://host/index.js.md5")
        val reused = requireNotNull(artifacts.ensure(url))
        assertEquals("v1", reused.readText())
        assertEquals("md5 端点不可用时不得重复下载主体（仍查两个指纹）", before + 2, source.calls.get())
    }

    @Test
    fun updateStaysPendingUntilAccepted() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        val dir = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)

        assertTrue("下载后必须处于待验收状态", artifacts.isPending(dir))
        assertTrue(artifacts.accept(dir))
        assertFalse("验收后不得再是 pending", artifacts.isPending(dir))
        assertFalse("重复验收必须幂等", artifacts.accept(dir))
    }

    @Test
    fun rollbackRestoresPreviousBundleAndBlocksSameVersion() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        val dir = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)
        artifacts.accept(dir)

        source.payloads["https://host/index.js"] = "v2"
        source.payloads["https://host/index.js.md5"] = md5("v2")
        assertEquals("v2", requireNotNull(artifacts.ensure(url)).readText())
        assertTrue(artifacts.isPending(dir))

        val before = source.calls.get()
        assertTrue("回滚必须成功", artifacts.rollback(dir))
        assertEquals("回滚必须恢复上一版", "v1", File(dir, "index.js").readText())
        assertFalse(artifacts.isPending(dir))

        val reused = requireNotNull(artifacts.ensure(url))
        assertEquals("坏包版本不得再次下载", "v1", reused.readText())
        assertEquals("只允许再查两个 md5", before + 2, source.calls.get())
    }

    @Test
    fun rollbackWithoutPreviousDisablesBundle() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        val dir = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)

        assertFalse("没有上一版时可回滚但不能算恢复", artifacts.rollback(dir))
        assertFalse("没有任何上一版时必须删掉脚本", File(dir, "index.js").isFile)
        assertNull("坏包不得再次提供", artifacts.ensure(url))
    }

    @Test
    fun interruptedUpdateKeepsUsableBackup() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        val dir = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)
        artifacts.accept(dir)

        // 模拟上次提交中断：目录里已是新包、备份是更早的可用版、stamp 还是旧值、没有 pending
        File(dir, "index.js").writeText("v2", Charsets.UTF_8)
        File(dir, "previous").mkdirs()
        File(dir, "previous/index.js").writeText("v0", Charsets.UTF_8)
        source.payloads["https://host/index.js"] = "v2"
        source.payloads["https://host/index.js.md5"] = md5("v2")

        requireNotNull(artifacts.ensure(url))
        assertEquals("中断前留下的可用备份不得被这次更新清掉", "v0", File(dir, "previous/index.js").readText())
    }

    @Test
    fun acceptDropsPreviousCopy() {
        val source = FakeSource("v1", md5("v1"))
        source.payloads["https://host/index.js.md5"] = source.stamp
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))
        val dir = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)
        artifacts.accept(dir)

        source.payloads["https://host/index.js"] = "v2"
        source.payloads["https://host/index.js.md5"] = md5("v2")
        requireNotNull(artifacts.ensure(url))
        assertTrue(artifacts.accept(dir))
        assertFalse("验收后不得再留着上一版", File(dir, "previous").isDirectory)
    }

    @Test
    fun stampFallsBackToLocalDigestWithoutRemoteMd5() {
        val source = FakeSource("local-only", "")
        source.payloads["https://host/index.js"] = source.body
        val artifacts = DesktopNodeArtifacts(root, source::fetch)
        val url = requireNotNull(DesktopNodeArtifacts.resolve("https://host/index.js"))

        val script = requireNotNull(artifacts.ensure(url))
        val stamp = File(script.parentFile, ".stamp")
        assertEquals(md5("local-only"), stamp.readText())
    }

    @Test
    fun resolveLocalDirectoryAndIndexFile() {
        val dir = localBundle("dist", "console.log(1)")
        val byDir = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        assertEquals(dir.canonicalPath, byDir.jsUrl)
        assertEquals(dir.canonicalFile, byDir.localDir)
        assertEquals("", byDir.md5Url)

        val byFile = requireNotNull(DesktopNodeArtifacts.resolve(File(dir, "index.js").absolutePath))
        assertEquals(dir.canonicalPath, byFile.jsUrl)

        val byUrl = requireNotNull(
            DesktopNodeArtifacts.resolve("file:///" + File(dir, "index.js").absolutePath.replace('\\', '/')),
        )
        assertEquals(dir.canonicalPath, byUrl.jsUrl)
    }

    @Test
    fun resolveLocalRejectsDirectoryWithoutIndex() {
        val dir = File(root, "empty").apply { mkdirs() }
        assertNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        assertNull(DesktopNodeArtifacts.resolve("https://host/index.js")?.localDir)
        assertTrue(DesktopNodeArtifacts.looksLocal(dir.absolutePath))
        assertFalse(DesktopNodeArtifacts.looksLocal("https://host/index.js"))
        assertFalse(DesktopNodeArtifacts.looksLocal("node:https://host/index.js#/spider/a/3"))
    }

    @Test
    fun ensureLocalCopiesIndexAndConfig() {
        val dir = localBundle("dist", "console.log(1)")
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        val script = requireNotNull(artifacts.ensure(url))
        assertEquals("console.log(1)", script.readText())
        assertEquals(root.canonicalFile, script.canonicalFile.parentFile.parentFile)
        val config = artifacts.configFile(requireNotNull(script.parentFile))
        assertEquals("config.js", config?.name)
        assertTrue(config!!.readText(Charsets.UTF_8).contains("module.exports"))
    }

    @Test
    fun ensureLocalRejectsMd5Mismatch() {
        val dir = localBundle("bad", "console.log(1)")
        File(dir, "index.js.md5").writeText(md5("other"), Charsets.UTF_8)
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        assertNull(artifacts.ensure(url))
    }

    @Test
    fun ensureLocalWithoutMd5UsesContentDigest() {
        val dir = File(root, "plain").apply { mkdirs() }
        File(dir, "index.js").writeText("only-index", Charsets.UTF_8)
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        val script = requireNotNull(artifacts.ensure(url))
        assertEquals(md5("only-index"), File(script.parentFile, ".stamp").readText())
        assertNull("没有配置时不得伪造 config", artifacts.configFile(requireNotNull(script.parentFile)))
    }

    @Test
    fun ensureLocalReusesUntilContentChanges() {
        val dir = localBundle("dist", "v1")
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        val first = requireNotNull(artifacts.ensure(url))
        assertEquals(first, requireNotNull(artifacts.ensure(url)))

        File(dir, "index.js").writeText("v2", Charsets.UTF_8)
        File(dir, "index.js.md5").writeText(md5("v2"), Charsets.UTF_8)
        assertEquals("v2", requireNotNull(artifacts.ensure(url)).readText())
    }

    @Test
    fun ensureLocalConfigChangeRefreshesBundle() {
        val dir = localBundle("dist", "v1", config = "module.exports = {a:1}")
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        val cache = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)
        assertEquals("config.js", artifacts.configFile(cache)?.name)

        File(dir, "index.config.js").writeText("{\"a\":2}", Charsets.UTF_8)
        File(dir, "index.config.js.md5").writeText(md5("{\"a\":2}"), Charsets.UTF_8)
        requireNotNull(artifacts.ensure(url))
        assertEquals("config.json", artifacts.configFile(cache)?.name)
        assertFalse("旧后缀的配置必须清掉", File(cache, "config.js").isFile)
    }

    @Test
    fun staleCopyIsReturnedWhenSourceDirectoryDisappears() {
        val dir = localBundle("dist", "v1")
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        requireNotNull(artifacts.ensure(url))
        dir.deleteRecursively()
        assertEquals("源目录消失后必须继续用副本", "v1", artifacts.ensure(url)?.readText())
    }

    @Test
    fun resolveReturnsNullWhenSourceDirectoryDeleted() {
        val dir = localBundle("dist", "v1")
        val artifacts = DesktopNodeArtifacts(root) { null }
        requireNotNull(artifacts.ensure(requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))))
        dir.deleteRecursively()
        assertNull("源目录消失后 resolve 必须失败，不能静默用副本", DesktopNodeArtifacts.resolve(dir.absolutePath))
    }

    @Test
    fun removeDropsLocalCache() {
        val dir = localBundle("dist", "v1")
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        val cache = requireNotNull(requireNotNull(artifacts.ensure(url)).parentFile)
        assertTrue(artifacts.remove(url))
        assertFalse(cache.isDirectory)
    }

    @Test
    fun ensureLocalConfigMd5MismatchKeepsPreviousBundle() {
        val dir = localBundle("dist", "v1", config = "module.exports = {a:1}")
        val artifacts = DesktopNodeArtifacts(root) { null }
        val url = requireNotNull(DesktopNodeArtifacts.resolve(dir.absolutePath))
        val first = requireNotNull(artifacts.ensure(url))
        assertEquals("config.js", artifacts.configFile(requireNotNull(first.parentFile))?.name)

        File(dir, "index.config.js").writeText("module.exports = {a:2}", Charsets.UTF_8)
        File(dir, "index.config.js.md5").writeText(md5("other"), Charsets.UTF_8)
        val kept = requireNotNull(artifacts.ensure(url))
        assertEquals("配置指纹不符时必须保留旧整包", "v1", kept.readText())
        assertEquals("config.js", artifacts.configFile(requireNotNull(kept.parentFile))?.name)
    }

    @Test
    fun localFileUrlKeepsPlusAndUnc() {
        assertEquals("\\\\server\\share\\dist", DesktopNodeArtifacts.localFileOf("file://server/share/dist")?.path)
        assertEquals("a+b", DesktopNodeArtifacts.localFileOf("file:///D:/a+b")?.name)
    }

    @Test
    fun parseStampReadsFirstValidTokenOnly() {
        val valid = "0123456789abcdef0123456789abcdef"
        assertEquals(valid, DesktopNodeArtifacts.parseStamp((valid + "\nignored").toByteArray()))
        assertEquals(valid, DesktopNodeArtifacts.parseStamp(("  " + valid + "  extra").toByteArray()))
        assertNull(DesktopNodeArtifacts.parseStamp(null))
        assertNull(DesktopNodeArtifacts.parseStamp(ByteArray(0)))
        assertNull(DesktopNodeArtifacts.parseStamp("not-a-md5".toByteArray()))
        assertNull("31 位不是合法指纹", DesktopNodeArtifacts.parseStamp("0123456789abcdef0123456789abcde".toByteArray()))
    }
}
