package com.github.avbox.osc.sourcedata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceViewModelWiringTest {

    @Suppress("UNCHECKED_CAST")
    private fun <T> field(target: Any, name: String): T {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        return f.get(target) as T
    }

    private fun loader(impl: SourceQueriesImpl, name: String): Any = field<Any>(impl, name)

    @Test
    fun facadeChannelsAreTheDelegateChannels() {
        val vm = SourceViewModel()
        val impl = vm.impl
        assertSame("sortResult 通道身份不符 ⇒ 首页分类会收不到数据", vm.sortResult, impl.sortResult)
        assertSame(vm.listResult, impl.listResult)
        assertSame(vm.searchResult, impl.searchResult)
        assertSame(vm.detailResult, impl.detailResult)
        assertSame(vm.actionResult, impl.actionResult)
        assertSame(vm.playResult, impl.playResult)
        assertSame(vm.preloadResult, impl.preloadResult)
    }

    @Test
    fun channelsAreTheSameInstancesAcrossFacadeParserAndEnricher() {
        val impl = SourceViewModel().impl
        val parser = field<SourceResultParser>(impl, "resultParser")
        val enricher = field<DetailEnricher>(impl, "enricher")
        val resolver = field<Any>(impl, "enricher")

        assertTrue("详情富化必须由 app 侧 resolver 承担(push/迅雷留在 app)", resolver is PushDetailResolver)
        assertSame("search 通道身份不符 ⇒ 搜索会走错分投分支", impl.searchResult, field(parser, "searchResult"))
        assertSame("detail 通道身份不符 ⇒ 详情会跳过 push/迅雷后处理", impl.detailResult, field(parser, "detailResult"))
        assertSame("resolver 也必须拿同一个 detail 通道(它自己回投结果)", impl.detailResult, field(resolver, "detailResult"))
        assertSame("解析器与 resolver 必须是同一个 resolver 实例", enricher, field(parser, "detailEnricher"))
    }

    @Test
    fun everyLoaderGetsTheFacadeChannelInstance() {
        val impl = SourceViewModel().impl
        assertSame(impl.sortResult, field(loader(impl, "sortLoader"), "sortResult"))
        assertSame(impl.listResult, field(loader(impl, "listLoader"), "listResult"))
        assertSame(impl.detailResult, field(loader(impl, "detailLoader"), "detailResult"))
        assertSame(impl.searchResult, field(loader(impl, "searchLoader"), "searchResult"))
        assertSame(impl.playResult, field(loader(impl, "playLoader"), "playResult"))
        assertSame(impl.preloadResult, field(loader(impl, "playLoader"), "preloadResult"))
    }

    @Test
    fun sevenChannelsAreDistinctInstances() {
        val impl = SourceViewModel().impl
        val channels = listOf(
            impl.sortResult, impl.listResult, impl.searchResult, impl.detailResult,
            impl.actionResult, impl.playResult, impl.preloadResult,
        )
        assertEquals("通道被复用会互相串扰(如预载结果顶掉真实取流)", 7, channels.toSet().size)
    }

    @Test
    fun loadersShareTheRuntimeStateCacheInstances() {
        val impl = SourceViewModel().impl
        val sort = loader(impl, "sortLoader")
        assertSame(
            "extendCache 接线断了 ⇒ 换源清理清了副本、Loader 还在用旧的",
            SourceRuntimeState.extendCache,
            field(sort, "extendCache"),
        )
        assertSame("sortCache 必须就是运行期状态里那一份(上限/access-order 语义靠它)", SourceRuntimeState.sortCache, field(sort, "sortCache"))
        assertSame(SourceRuntimeState.extendCache, field(loader(impl, "listLoader"), "extendCache"))
        assertSame(SourceRuntimeState.extendCache, field(loader(impl, "detailLoader"), "extendCache"))
        assertSame(SourceRuntimeState.extendCache, field(loader(impl, "searchLoader"), "extendCache"))
        assertSame(SourceRuntimeState.extendCache, field(loader(impl, "playLoader"), "extendCache"))
        assertSame(
            "详情响应缓存接线断了 ⇒ 清缓存清了副本、Loader 还在用旧的",
            SourceRuntimeState.detailCache,
            field(loader(impl, "detailLoader"), "detailCache"),
        )
    }
}
