package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceHelperPlayListTest {

    private fun detail(playUrl: String): AbsXml {
        val urlInfo = Movie.Video.UrlBean.UrlInfo()
        urlInfo.flag = "主线"
        urlInfo.urls = playUrl
        val urlBean = Movie.Video.UrlBean()
        urlBean.infoList = arrayListOf(urlInfo)
        val video = Movie.Video()
        video.urlBean = urlBean
        val movie = Movie()
        movie.videoList = arrayListOf(video)
        val data = AbsXml()
        data.movie = movie
        return data
    }

    private fun names(playUrl: String): List<String> {
        val data = detail(playUrl)
        SourceHelper.absXml(data, "src")
        val beanList = data.movie?.videoList?.get(0)?.urlBean?.infoList?.get(0)?.beanList
        return beanList.orEmpty().map { it.name.orEmpty() }
    }

    @Test
    fun blankNameBeforeSeparator_fallsBackToIndex() {
        assertEquals(listOf("1", "2"), names("\$http://x/1#\$http://x/2"))
    }

    @Test
    fun blankNameMidList_keepsOriginalAndCountsPosition() {
        assertEquals(listOf("第1集", "2", "第3集"), names("第1集\$http://x/1#\$http://x/2#第3集\$http://x/3"))
    }

    @Test
    fun whitespaceName_isTreatedAsBlank() {
        assertEquals(listOf("1", "2"), names("  \$http://x/1#\t\$http://x/2"))
    }

    @Test
    fun urlWithoutSeparator_usesIndexName() {
        assertEquals(listOf("1", "2"), names("http://x/1#http://x/2"))
    }

    @Test
    fun namedItems_areKeptVerbatim() {
        assertEquals(listOf("正片", "花絮"), names("正片\$http://x/1#花絮\$http://x/2"))
    }
}
