package com.github.avbox.desktop

import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.sourcedata.SourceChannel
import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.sourcedata.SourceRuntimeState
import com.github.avbox.osc.ui.page.HomePartitionState
import com.github.avbox.osc.util.KV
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

class DesktopHomeControllerTest {

    private class FakeQueries : SourceQueries {

        override val sortResult = SourceChannel<AbsSortXml?>()
        override val listResult = SourceChannel<AbsXml?>()
        override val folderResult = SourceChannel<AbsXml?>()
        override val searchResult = SourceChannel<AbsXml?>()
        override val detailResult = SourceChannel<AbsXml?>()
        override val actionResult = SourceChannel<JSONObject?>()
        override val playResult = SourceChannel<JSONObject?>()
        override val preloadResult = SourceChannel<JSONObject?>()

        val sortCalls = CopyOnWriteArrayList<Pair<String?, Boolean>>()
        val listCalls = CopyOnWriteArrayList<Triple<String?, String?, Int>>()

        override fun getSort(sourceKey: String?, withRec: Boolean) {
            sortCalls.add(sourceKey to withRec)
        }

        override fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) {
            listCalls.add(Triple(sourceKey, sortData?.id, page))
        }

        override fun getFolderList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) = Unit

        override fun getDetail(sourceKey: String?, urlid: String, fallback: Boolean, requestToken: Int?) = Unit
        override fun cancelDetail() = Unit
        override fun getSearch(sourceKey: String?, wd: String?, searchToken: String?) = Unit
        override fun cancelSearch() = Unit
        override fun action(sourceKey: String?, action: String?) = Unit
        override fun getPlay(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) = Unit
        override fun getPlayForPreload(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) = Unit
        override fun cancelPlayRequest() = Unit
        override fun checkThunder(data: AbsXml, index: Int) = Unit
    }

    private val root = File(System.getProperty("java.io.tmpdir"), "avbox-s5-home-" + System.nanoTime())

    private val config = """{"sites":[{"key":"demo","name":"最小源","type":3,"api":"https://example.com/spider.py"}]}"""

    @Before
    fun setUp() {
        DesktopPlatformEnv.install(root)
        KV.install(PlatformEnv.current().store)
        DesktopConfigStore.clear()
        DesktopConfigStore.importFromText(config, "test")
    }

    @After
    fun tearDown() {
        SourceRuntimeState.clearRuntimeCache()
        DesktopConfigStore.clear()
        root.deleteRecursively()
    }

    private fun controller(queries: FakeQueries): DesktopHomeController {
        return DesktopHomeController(queries, CoroutineScope(Dispatchers.Unconfined))
    }

    private fun sortXml(vararg ids: String): AbsSortXml {
        val sortList = ids.map { MovieSort.SortData(it, "分类$it") }
        val movieSort = MovieSort()
        movieSort.sortList = sortList.toMutableList()
        val xml = AbsSortXml()
        xml.classes = movieSort
        return xml
    }

    private fun video(id: String): Movie.Video {
        val video = Movie.Video()
        video.id = id
        video.name = id
        return video
    }

    private fun listXml(vararg ids: String): AbsXml {
        val movie = Movie()
        movie.videoList = ids.map { video(it) }.toMutableList()
        movie.pagecount = 0
        val xml = AbsXml()
        xml.sourceKey = "demo"
        xml.movie = movie
        return xml
    }

    @Test
    fun sortResultDrivesTabsAndRecVideos() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)

        assertEquals("必须按 home 源取分类", listOf("demo" to true), queries.sortCalls)

        val xml = sortXml("a", "b")
        xml.videoList = mutableListOf(video("rec1"))
        queries.sortResult.postValue(xml)

        assertEquals(listOf("a", "b"), home.sorts.map { it.id })
        assertEquals("a", home.activeSortId)
        assertEquals(2, home.partitions.size)
        assertEquals(listOf("rec1"), home.partitions["a"]?.videos?.map { it.id })
        assertEquals(HomePartitionState.Ready, home.partitions["a"]?.state)
        assertEquals(HomePartitionState.Idle, home.partitions["b"]?.state)
        assertFalse("首页推荐位已够,不该再发列表请求", queries.listCalls.isNotEmpty())
    }

    @Test
    fun switchingSourceClearsStaleSorts() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a", "b"))
        assertEquals(2, home.sorts.size)

        home.selectHomeSource("other")

        assertTrue("切源后不得残留上一个源的分类", home.sorts.isEmpty())
        assertTrue(home.partitions.isEmpty())
        assertNull(home.activeSortId)
    }

    @Test
    fun restartClearsStaleSorts() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a"))
        assertEquals(1, home.sorts.size)

        home.start(null)

        assertTrue(home.sorts.isEmpty())
        assertTrue(home.partitions.isEmpty())
    }

    @Test
    fun selectingSortRequestsFirstPageAndAppliesResult() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a", "b"))

        home.selectSort("b")
        assertEquals("a 的请求还在飞, b 只能排队", 1, queries.listCalls.size)
        assertEquals(HomePartitionState.Loading, home.partitions["b"]?.state)

        queries.listResult.postValue(listXml("v1"))
        assertEquals("a 落地后立刻补发 b", Triple("demo", "b", 1), queries.listCalls.last())
        assertEquals("a 的数据只能落在 a", listOf("v1"), home.partitions["a"]?.videos?.map { it.id })

        queries.listResult.postValue(listXml("v2"))
        assertEquals(listOf("v2"), home.partitions["b"]?.videos?.map { it.id })
        assertEquals(HomePartitionState.Ready, home.partitions["b"]?.state)
        assertEquals(2, home.partitions["b"]?.nextPage)
    }

    @Test
    fun inFlightListResultNeverLandsInAnotherSort() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a", "b"))

        home.selectSort("b")
        queries.listResult.postValue(listXml("a1"))

        assertEquals(listOf("a1"), home.partitions["a"]?.videos?.map { it.id })
        assertTrue("b 不能被 a 的回包污染", home.partitions["b"]?.videos.isNullOrEmpty())
        assertEquals(HomePartitionState.Loading, home.partitions["b"]?.state)

        queries.listResult.postValue(listXml("b1"))
        assertEquals(listOf("b1"), home.partitions["b"]?.videos?.map { it.id })
    }

    @Test
    fun loadMoreAppendsNextPageWithoutDuplicates() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a"))
        home.selectSort("a")
        queries.listResult.postValue(listXml("v1"))

        home.loadMore("a")
        assertEquals(Triple("demo", "a", 2), queries.listCalls.last())
        queries.listResult.postValue(listXml("v1", "v2"))

        assertEquals(listOf("v1", "v2"), home.partitions["a"]?.videos?.map { it.id })
        assertEquals(3, home.partitions["a"]?.nextPage)
    }

    @Test
    fun loadMoreKeepsReadyStateInsteadOfSkeleton() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a"))
        queries.listResult.postValue(listXml("v1"))
        assertEquals(HomePartitionState.Ready, home.partitions["a"]?.state)

        home.loadMore("a")
        assertEquals("翻页不得把已就绪分区打回骨架", HomePartitionState.Ready, home.partitions["a"]?.state)
        assertEquals("已加载内容必须留在屏幕上", listOf("v1"), home.partitions["a"]?.videos?.map { it.id })

        queries.listResult.postValue(listXml("v1", "v2"))
        assertEquals(listOf("v1", "v2"), home.partitions["a"]?.videos?.map { it.id })
    }

    @Test
    fun failedSortMarksLoadFailure() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)

        val failed = AbsSortXml()
        failed.loadFailed = true
        queries.sortResult.postValue(failed)

        assertTrue(home.sortLoadFailed)
        assertTrue(home.sorts.isEmpty())
    }

    @Test
    fun refreshClearsCacheAndKeepsSpinnerUntilListLands() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a"))
        queries.listResult.postValue(listXml("v1"))
        SourceRuntimeState.sortCache["demo"] = sortXml("a")
        val sortCalls = queries.sortCalls.size

        home.refresh()

        assertTrue(home.refreshing)
        assertTrue("刷新必须清掉运行期缓存", SourceRuntimeState.sortCache.isEmpty())
        assertEquals("刷新必须重新取分类", sortCalls + 1, queries.sortCalls.size)
        assertTrue(queries.sortCalls.last().second)

        queries.sortResult.postValue(sortXml("a"))
        assertTrue("分类回来但首页列表还没到, 指示器不能提前收", home.refreshing)

        queries.listResult.postValue(listXml("v2"))
        assertFalse(home.refreshing)
        assertEquals(listOf("v2"), home.partitions["a"]?.videos?.map { it.id })
    }

    @Test
    fun refreshWithoutSourceDoesNotStickSpinner() {
        DesktopConfigStore.clear()
        val queries = FakeQueries()
        val home = controller(queries)

        home.refresh()

        assertFalse(home.refreshing)
        assertTrue("没有可用源时不该发请求", queries.sortCalls.isEmpty())
    }

    @Test
    fun applyFilterKeepsSortAndRequestsFirstPage() {
        val queries = FakeQueries()
        val home = controller(queries)
        home.start(null)
        queries.sortResult.postValue(sortXml("a"))
        home.selectSort("a")
        queries.listResult.postValue(listXml("v1"))

        home.applyFilter("a", mapOf("f" to "1"))

        assertEquals(Triple("demo", "a", 1), queries.listCalls.last())
        assertEquals("1", home.sorts.first { it.id == "a" }.filterSelect["f"])
    }
}
