package com.github.avbox.desktop

import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.VodInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopDetailInfoTest {

    private fun video(vararg lines: Pair<String, List<String>>): Movie.Video {
        val video = Movie.Video()
        video.name = "测试剧"
        val urlBean = Movie.Video.UrlBean()
        val infoList = ArrayList<Movie.Video.UrlBean.UrlInfo>()
        for ((flag, episodes) in lines) {
            val urlInfo = Movie.Video.UrlBean.UrlInfo()
            urlInfo.flag = flag
            val beanList = ArrayList<Movie.Video.UrlBean.UrlInfo.InfoBean>()
            episodes.forEachIndexed { index, name ->
                beanList.add(Movie.Video.UrlBean.UrlInfo.InfoBean(name, "http://x/$flag/$index"))
            }
            urlInfo.beanList = beanList
            infoList.add(urlInfo)
        }
        urlBean.infoList = infoList
        video.urlBean = urlBean
        return video
    }

    @Test
    fun picksFirstLineWhenNoHistory() {
        val info = buildDetailInfo(
            video("线路一" to listOf("第1集", "第2集"), "线路二" to listOf("第1集")),
            "v1",
            null,
            "src",
        )
        assertEquals("v1", info.id)
        assertEquals("src", info.sourceKey)
        assertEquals("线路一", info.playFlag)
        assertEquals(0, info.playIndex)
        assertFalse(info.reverseSort)
    }

    @Test
    fun restoresHistorySelection() {
        val record = VodInfo(id = "v1", playFlag = "线路二", playIndex = 0, playerCfg = "cfg", reverseSort = false)
        val info = buildDetailInfo(
            video("线路一" to listOf("第1集", "第2集"), "线路二" to listOf("第1集")),
            "v1",
            record,
            "src",
        )
        assertEquals("线路二", info.playFlag)
        assertEquals("cfg", info.playerCfg)
    }

    @Test
    fun fallsBackWhenHistoryLineDisappeared() {
        val record = VodInfo(id = "v1", playFlag = "已失效线路", playIndex = 3, reverseSort = false)
        val info = buildDetailInfo(
            video("线路一" to listOf("第1集", "第2集")),
            "v1",
            record,
            "src",
        )
        assertEquals("线路一", info.playFlag)
        assertEquals(1, info.playIndex)
    }

    @Test
    fun reverseSortFlipsEpisodeOrder() {
        val record = VodInfo(id = "v1", playFlag = "线路一", playIndex = 0, reverseSort = true)
        val info = buildDetailInfo(
            video("线路一" to listOf("第1集", "第2集", "第3集")),
            "v1",
            record,
            "src",
        )
        assertTrue(info.reverseSort)
        assertEquals(listOf("第3集", "第2集", "第1集"), info.seriesMap?.get("线路一")?.map { it.name })
    }

    @Test
    fun clampsPlayIndexIntoRange() {
        val record = VodInfo(id = "v1", playFlag = "线路一", playIndex = 99, reverseSort = false)
        val info = buildDetailInfo(
            video("线路一" to listOf("第1集", "第2集")),
            "v1",
            record,
            "src",
        )
        assertEquals(1, info.playIndex)
    }

    @Test
    fun fallsBackToPlaceholderName() {
        val video = video("线路一" to listOf("第1集"))
        video.name = null
        val info = buildDetailInfo(video, "v1", null, "src")
        assertEquals("TVBox", info.name)
    }
}
