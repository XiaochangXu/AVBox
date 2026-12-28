package com.github.avbox.desktop

import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.SourceChannel
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopSearchControllerTest {

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-desktop-search-" + System.nanoTime())

    private class FakeQueries : SourceQueries {

        override val sortResult = SourceChannel<AbsSortXml?>()
        override val listResult = SourceChannel<AbsXml?>()
        override val folderResult = SourceChannel<AbsXml?>()
        override val searchResult = SourceChannel<AbsXml?>()
        override val detailResult = SourceChannel<AbsXml?>()
        override val actionResult = SourceChannel<JSONObject?>()
        override val playResult = SourceChannel<JSONObject?>()
        override val preloadResult = SourceChannel<JSONObject?>()

        val searchCalls = CopyOnWriteArrayList<String?>()

        override fun getSort(sourceKey: String?, withRec: Boolean) = Unit

        override fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) = Unit

        override fun getFolderList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) = Unit

        override fun getDetail(sourceKey: String?, urlid: String, fallback: Boolean, requestToken: Int?) = Unit

        override fun cancelDetail() = Unit

        override fun getSearch(sourceKey: String?, wd: String?, searchToken: String?) {
            searchCalls.add(sourceKey)
        }

        override fun cancelSearch() = Unit

        override fun action(sourceKey: String?, action: String?) = Unit

        override fun getPlay(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) = Unit

        override fun getPlayForPreload(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) = Unit

        override fun cancelPlayRequest() = Unit

        override fun checkThunder(data: AbsXml, index: Int) = Unit
    }

    private val sources = listOf(
        bean("py_demo", "https://host/spider.py", 3),
        bean("csp_demo", "csp_Demo", 3, "https://host/spider.jar"),
        bean("json_src", "https://host/api.php", 0),
    )

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopConfigStore.clear()
    }

    @After
    fun tearDown() {
        DesktopConfigStore.clear()
        root.deleteRecursively()
    }

    private fun bean(key: String, api: String, type: Int, jar: String = ""): SourceBean = SourceBean().apply {
        this.key = key
        name = key
        this.api = api
        this.type = type
        this.jar = jar
        searchable = 1
    }

    private fun video(name: String): Movie.Video = Movie.Video().apply {
        id = name
        this.name = name
    }

    private fun controller(queries: SourceQueries, picked: Set<String>): DesktopSearchController =
        DesktopSearchController(
            queries = queries,
            scope = CoroutineScope(Dispatchers.Unconfined),
            sourcesProvider = { sources },
            pickedProvider = { picked },
            homeKeyProvider = { "py_demo" },
        )

    @Test
    fun skipsUnsupportedSourcesWhenSearching() {
        val queries = FakeQueries()
        val search = controller(queries, setOf("py_demo", "csp_demo", "json_src"))
        search.search("测试")
        assertEquals(listOf("json_src", "py_demo"), queries.searchCalls.map { it.orEmpty() }.sorted())
        assertEquals(2, search.results.size)
        assertFalse(search.sitesEmpty)
    }

    @Test
    fun exactMatchSettingFiltersResults() {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date())
        KV.put(KVKeys.HOME_HOT, "示例热词")
        KV.put(KVKeys.HOME_HOT_DAY, today)
        DesktopConfigStore.setExactMatch(true)
        val queries = FakeQueries()
        val search = controller(queries, setOf("py_demo"))
        search.start()
        search.search("凡人修仙传")
        assertTrue("精确搜索必须读桌面端自己的设置", search.exactMatch)

        val xml = AbsXml().apply {
            searchToken = "1"
            sourceKey = "py_demo"
            movie = Movie().apply {
                videoList = mutableListOf(video("凡人修仙传 第01集"), video("凡人修仙传"))
            }
        }
        queries.searchResult.postValue(xml)

        assertEquals(listOf("凡人修仙传"), search.results[0].videos.map { it.name })
    }

    @Test
    fun allPickedSourcesUnsupportedReportsEmptySites() {
        val queries = FakeQueries()
        val search = controller(queries, setOf("csp_demo"))
        search.search("测试")
        assertTrue(queries.searchCalls.isEmpty())
        assertTrue(search.sitesEmpty)
        assertFalse(search.running)
        assertTrue(search.results.isEmpty())
    }

    @Test
    fun resetClearsResultStateAndSelection() {
        DesktopConfigStore.setExactMatch(true)
        val queries = FakeQueries()
        val search = controller(queries, setOf("py_demo", "json_src"))
        search.search("测试")
        assertEquals(2, search.results.size)
        assertTrue(search.running)
        assertTrue(search.exactMatch)
        search.selectSource("py_demo")

        search.reset()

        assertTrue(search.results.isEmpty())
        assertFalse(search.running)
        assertEquals("", search.query)
        assertEquals("", search.searchedTitle)
        assertFalse(search.exactMatch)
        assertNull(search.selectedSource)
    }

    @Test
    fun resetClearsSitesEmptyAfterNoSearchableSource() {
        val search = controller(FakeQueries(), setOf("csp_demo"))
        search.search("测试")
        assertTrue(search.sitesEmpty)

        search.reset()

        assertFalse(search.sitesEmpty)
        assertFalse(search.running)
        assertTrue(search.results.isEmpty())
    }
}
