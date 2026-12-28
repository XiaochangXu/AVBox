package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class DesktopSourceSupportTest {

    private fun spider(api: String, jar: String = ""): SourceBean = SourceBean().apply {
        key = "k"
        name = "源"
        type = 3
        this.api = api
        this.jar = jar
    }

    @Test
    fun spiderSourcesSupportPyAndNode() {
        assertNull(DesktopSourceSupport.unsupportedLabel(spider("https://host/spider.py")))
        assertNull(DesktopSourceSupport.unsupportedLabel(spider("https://host/index.js")))
        assertNull(DesktopSourceSupport.unsupportedLabel(spider("https://host/index.js.md5")))
        assertNull(DesktopSourceSupport.unsupportedLabel(spider("https://host/index.js?token=1")))
    }

    @Test
    fun jarSpiderIsLabeledWithReason() {
        val bean = spider("csp_Demo", "https://host/spider.jar")
        assertEquals(DesktopSourceSupport.JAR_LABEL, DesktopSourceSupport.unsupportedLabel(bean))
        assertEquals(DesktopSourceSupport.JAR_DETAIL, DesktopSourceSupport.unsupportedDetail(bean))
    }

    @Test
    fun otherSpiderApiIsLabeledByType() {
        val bean = spider("clan://local/box.json")
        assertEquals(DesktopSourceSupport.TYPE_LABEL, DesktopSourceSupport.unsupportedLabel(bean))
        assertEquals(DesktopSourceSupport.TYPE_DETAIL, DesktopSourceSupport.unsupportedDetail(bean))
    }

    @Test
    fun emptySpiderApiIsLabeledMissingAddress() {
        val bean = SourceBean().apply { key = "k"; type = 3 }
        assertEquals(DesktopSourceSupport.EMPTY_LABEL, DesktopSourceSupport.unsupportedLabel(bean))
    }

    @Test
    fun emptyDirectApiIsAlsoUnusable() {
        listOf(0, 1, 4).forEach { type ->
            val bean = SourceBean().apply { key = "k"; this.type = type }
            assertEquals("type=$type 无地址同样不可用", DesktopSourceSupport.EMPTY_LABEL, DesktopSourceSupport.unsupportedLabel(bean))
        }
    }

    @Test
    fun directApiTypesNeedNoSpider() {
        listOf(0, 1, 4).forEach { type ->
            val bean = SourceBean().apply {
                key = "k"
                this.type = type
                api = "https://host/api.php/provide/vod"
            }
            assertNull("type=$type 走直连 API", DesktopSourceSupport.unsupportedLabel(bean))
        }
    }

    @Test
    fun unknownTypeIsLabeled() {
        val bean = SourceBean().apply { key = "k"; type = 9; api = "https://host/api" }
        assertEquals(DesktopSourceSupport.TYPE_LABEL, DesktopSourceSupport.unsupportedLabel(bean))
    }

    @Test
    fun usableCountSkipsUnsupportedSources() {
        val sources = listOf(
            spider("https://host/spider.py"),
            spider("csp_Demo", "https://host/spider.jar"),
            SourceBean().apply { key = "c"; type = 1; api = "https://host/api.php" },
        )
        assertEquals(2, DesktopSourceSupport.usableCount(sources))
    }

    @Test
    fun spiderKindClassifiesApi() {
        assertEquals(DesktopSpiderKind.Py, DesktopSourceSupport.spiderKind("https://host/a.py"))
        assertEquals(DesktopSpiderKind.Py, DesktopSourceSupport.spiderKind("https://host/a.py?x=1"))
        assertEquals(DesktopSpiderKind.Node, DesktopSourceSupport.spiderKind("https://host/a.js.md5"))
        assertEquals(DesktopSpiderKind.Node, DesktopSourceSupport.spiderKind("https://host/a.js?x=1"))
        assertEquals(DesktopSpiderKind.Node, DesktopSourceSupport.spiderKind("https://host/dir.py/index.js"))
        assertEquals(DesktopSpiderKind.None, DesktopSourceSupport.spiderKind("https://sub.pytv.com/tv.json"))
        assertEquals(DesktopSpiderKind.None, DesktopSourceSupport.spiderKind("https://host/a.jsp"))
        assertEquals(DesktopSpiderKind.None, DesktopSourceSupport.spiderKind("csp_A"))
        assertEquals(DesktopSpiderKind.None, DesktopSourceSupport.spiderKind(""))
    }

    @Test
    fun localBundleIsClassifiedAsNode() {
        val dir = File(System.getProperty("java.io.tmpdir"), "avbox-local-node-" + System.nanoTime())
        try {
            dir.mkdirs()
            File(dir, "index.js").writeText("module.exports = {}", Charsets.UTF_8)
            assertNull("本地 bundle 目录必须算可用源", DesktopSourceSupport.unsupportedLabel(spider(dir.absolutePath)))
            assertEquals(DesktopSpiderKind.Node, DesktopSourceSupport.spiderKind(dir.absolutePath))
            assertNull(DesktopSourceSupport.unsupportedLabel(spider(File(dir, "index.js").absolutePath)))
        } finally {
            dir.deleteRecursively()
        }
    }
}
