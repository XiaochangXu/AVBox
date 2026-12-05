package com.github.avbox.desktop

import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.sourcedata.SourceChannel
import com.github.avbox.osc.sourcedata.SourceQueries
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CopyOnWriteArrayList

class DesktopFolderControllerTest {

    private class FakeQueries : SourceQueries {

        override val sortResult = SourceChannel<AbsSortXml?>()
        override val listResult = SourceChannel<AbsXml?>()
        override val folderResult = SourceChannel<AbsXml?>()
        override val searchResult = SourceChannel<AbsXml?>()
        override val detailResult = SourceChannel<AbsXml?>()
        override val actionResult = SourceChannel<JSONObject?>()
        override val playResult = SourceChannel<JSONObject?>()
        override val preloadResult = SourceChannel<JSONObject?>()

        val folderCalls = CopyOnWriteArrayList<Triple<String?, String?, Int>>()

        override fun getSort(sourceKey: String?, withRec: Boolean) = Unit

        override fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) = Unit

        override fun getFolderList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) {
            folderCalls.add(Triple(sourceKey, sortData?.id, page))
        }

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

    private fun page(vararg ids: String, pageCount: Int = 0): AbsXml {
        val videos = ids.map { id ->
            Movie.Video().apply {
                this.id = id
                this.name = "片$id"
            }
        }
        val movie = Movie()
        movie.videoList = videos.toMutableList()
        movie.pagecount = pageCount
        val xml = AbsXml()
        xml.movie = movie
        return xml
    }

    private fun controller(queries: FakeQueries): DesktopFolderController =
        DesktopFolderController(queries, CoroutineScope(Dispatchers.Unconfined))

    @Test
    fun openRequestsFirstPageAndFillsVideos() {
        val queries = FakeQueries()
        val folder = controller(queries)
        folder.open("folder-1", "片单A", "demo")
        assertEquals(1, queries.folderCalls.size)
        assertEquals(Triple("demo", "folder-1", 0), queries.folderCalls[0])
        assertEquals(DesktopFolderState.Loading, folder.state)
        queries.folderResult.postValue(page("1", "2", pageCount = 3))
        assertEquals(DesktopFolderState.Ready, folder.state)
        assertEquals(2, folder.videos.size)
        assertEquals("片单A", folder.title)
        assertTrue(folder.hasMore)
    }

    @Test
    fun loadMoreAppendsAndDedupes() {
        val queries = FakeQueries()
        val folder = controller(queries)
        folder.open("folder-1", "片单A", "demo")
        queries.folderResult.postValue(page("1", "2", pageCount = 3))
        folder.loadMore()
        assertEquals(2, queries.folderCalls.size)
        assertEquals(1, queries.folderCalls[1].third)
        queries.folderResult.postValue(page("2", "3", pageCount = 3))
        assertEquals(3, folder.videos.size)
        assertEquals(listOf("1", "2", "3"), folder.videos.map { it.id })
    }

    @Test
    fun emptyFirstPageShowsEmptyState() {
        val queries = FakeQueries()
        val folder = controller(queries)
        folder.open("folder-1", "片单A", "demo")
        queries.folderResult.postValue(page())
        assertEquals(DesktopFolderState.Empty, folder.state)
        assertFalse(folder.hasMore)
    }

    @Test
    fun lastPageStopsPaging() {
        val queries = FakeQueries()
        val folder = controller(queries)
        folder.open("folder-1", "片单A", "demo")
        queries.folderResult.postValue(page("1", pageCount = 2))
        folder.loadMore()
        queries.folderResult.postValue(page("2", pageCount = 2))
        assertEquals(2, folder.videos.size)
        assertFalse(folder.hasMore)
        folder.loadMore()
        assertEquals(2, queries.folderCalls.size)
    }
}
