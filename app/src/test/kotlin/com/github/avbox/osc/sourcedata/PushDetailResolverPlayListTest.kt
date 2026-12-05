package com.github.avbox.osc.sourcedata

import org.junit.Assert.assertEquals
import org.junit.Test

class PushDetailResolverPlayListTest {

    private fun names(playList: String): List<String> =
        PushDetailResolver.parsePlayList(playList).map { it.name.orEmpty() }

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
    fun itemWithoutSeparator_isDropped() {
        assertEquals(emptyList<String>(), names("http://x/1#http://x/2"))
    }

    @Test
    fun namedItems_areKeptVerbatim() {
        assertEquals(listOf("正片", "花絮"), names("正片\$http://x/1#花絮\$http://x/2"))
    }
}
