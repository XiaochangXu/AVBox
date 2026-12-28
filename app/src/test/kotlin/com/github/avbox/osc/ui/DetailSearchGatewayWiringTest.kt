package com.github.avbox.osc.ui

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.sourcedata.SourceChannel
import com.github.avbox.osc.sourcedata.SourceQueries
import java.lang.reflect.Proxy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailSearchGatewayWiringTest {

    private class FakeSource {
        val searchChannel = SourceChannel<AbsXml?>()
        val calls = ArrayList<List<Any?>>()

        val queries: SourceQueries = Proxy.newProxyInstance(
            SourceQueries::class.java.classLoader,
            arrayOf(SourceQueries::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getSearchResult" -> searchChannel
                else -> {
                    calls.add(listOf(method.name) + args.orEmpty().toList())
                    Unit
                }
            }
        } as SourceQueries
    }

    @Test
    fun resultsRequestsAndCancellationAllUseTheSameSourceQueries() = runTest {
        val caller = FakeSource()
        val other = FakeSource()
        val gateway = DetailViewModel.createSearchGateway(caller.queries)
        val received = ArrayList<AbsXml?>()
        val job = launch { gateway.results.collect { received.add(it) } }
        runCurrent()

        other.searchChannel.postValue(AbsXml())
        val expected = AbsXml()
        caller.searchChannel.postValue(expected)
        runCurrent()

        gateway.getSearch("B", "Alpha", "detail_7")
        gateway.cancelSearch()

        assertEquals(listOf(expected), received)
        assertEquals(
            listOf(
                listOf("getSearch", "B", "Alpha", "detail_7"),
                listOf("cancelSearch"),
            ),
            caller.calls,
        )
        assertTrue(other.calls.isEmpty())
        job.cancel()
    }
}
