package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsXml
import com.google.gson.Gson
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceResultParserDetailTest {

    private val body = """
        {"list":[{"vod_id":"v1","vod_name":"测试","vod_play_from":"线路一","vod_play_url":"第1集${'$'}http://x/1#第2集${'$'}http://x/2"}]}
    """.trimIndent()

    @Test
    fun postsDetailResultWhenNoEnricher() = runBlocking {
        val detail = SourceChannel<AbsXml?>()
        val parser = SourceResultParser(Gson(), SourceChannel(), detail, null)

        parser.json(detail, body, "src", "", 7)

        val data = detail.flow.first()
        assertEquals(7, data?.detailToken)
        assertEquals("src", data?.sourceKey)
        assertEquals(1, data?.movie?.videoList?.size)
    }

    @Test
    fun delegatesToEnricherWhenInstalled() = runBlocking {
        val detail = SourceChannel<AbsXml?>()
        var pushed = 0
        val enricher = object : DetailEnricher {
            override suspend fun checkPush(data: AbsXml): AbsXml {
                pushed++
                return data
            }

            override fun checkThunder(data: AbsXml, index: Int) = Unit
        }
        val parser = SourceResultParser(Gson(), SourceChannel(), detail, enricher)

        parser.json(detail, body, "src", "", 9)

        assertEquals(1, pushed)
    }
}
