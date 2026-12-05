package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.util.HashMap

class SourceQueriesFolderTest {

    private val bean = SourceBean().apply {
        key = "demo"
        name = "演示"
        api = "csp_Demo"
        type = 3
    }

    private val host = object : SpiderHost {

        override val name: String = "演示"

        override val key: String = "demo"

        override fun home(filter: Boolean): String = ""

        override fun homeVideo(): String = ""

        override fun category(tid: String?, pg: String, filter: Boolean, extend: HashMap<String, String>?): String =
            "{\"pagecount\":2,\"list\":[{\"vod_id\":\"$tid-$pg\",\"vod_name\":\"片\"}]}"

        override fun detail(ids: List<String>): String = ""

        override fun search(key: String?, quick: Boolean): String = ""

        override fun play(flag: String?, id: String, vipFlags: List<String>?): String? = null
    }

    @Before
    fun setUp() {
        SourceRegistry.install {
            object : SourceRegistry {

                override fun source(key: String?): SourceBean? = bean

                override fun sourceBeans(): List<SourceBean> = listOf(bean)

                override fun homeSourceBean(): SourceBean = bean

                override fun spider(bean: SourceBean): SpiderHost = host

                override fun vipParseFlags(): List<String> = emptyList()

                override fun remoteGateway(): RemoteSourceGateway? = null
            }
        }
    }

    @After
    fun tearDown() {
        SourceRegistry.install {
            object : SourceRegistry {

                override fun source(key: String?): SourceBean? = null

                override fun sourceBeans(): List<SourceBean> = emptyList()

                override fun homeSourceBean(): SourceBean? = null

                override fun spider(bean: SourceBean): SpiderHost? = null

                override fun vipParseFlags(): List<String> = emptyList()

                override fun remoteGateway(): RemoteSourceGateway? = null
            }
        }
    }

    @Test
    fun folderResultStaysOffHomeListChannel() = runBlocking {
        val queries = SourceQueriesImpl(dispatcher = { Dispatchers.Unconfined })
        val folder = async { withTimeout(10_000) { queries.folderResult.flow.first() } }
        yield()
        queries.getFolderList("demo", MovieSort.SortData("folder-9", "片单"), 0)
        val abs = folder.await()
        assertEquals(listOf<String?>("folder-9-0"), abs?.movie?.videoList?.map { it.id })
        assertEquals(2, abs?.movie?.pagecount)
        val leaked = withTimeoutOrNull(400) { queries.listResult.flow.first() }
        assertNull(leaked)
    }
}
