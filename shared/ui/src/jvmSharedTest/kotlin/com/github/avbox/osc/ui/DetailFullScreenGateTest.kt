package com.github.avbox.osc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class DetailFullScreenGateTest {

    private val loading = "内容还没加载好"
    private val empty = "暂无片源,可尝试换源或搜索"

    private fun reason(state: DetailPageState) =
        DetailFullScreenGate.refusalReason(state, loadingText = { loading }, emptyText = { empty })

    @Test
    fun refusedWhileDetailLoading() {
        assertEquals(loading, reason(DetailPageState.Loading))
    }

    @Test
    fun refusedWhenEmptyAndTellsSourceReason() {
        assertEquals("本接口免费分享！切勿上当！", reason(DetailPageState.Empty("本接口免费分享！切勿上当！")))
    }

    @Test
    fun refusedWhenEmptyWithoutUsableMsg() {
        assertEquals(empty, reason(DetailPageState.Empty(null)))
        assertEquals(empty, reason(DetailPageState.Empty("")))
        assertEquals(empty, reason(DetailPageState.Empty("   ")))
    }

    @Test
    fun allowedOnceReadyWithoutTouchingTexts() {
        var textsAsked = false
        val result = DetailFullScreenGate.refusalReason(
            DetailPageState.Ready,
            loadingText = { textsAsked = true; loading },
            emptyText = { textsAsked = true; empty },
        )
        assertNull(result)
        assertFalse(textsAsked)
    }
}
