package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.util.AppLog
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

class SourceQueriesImpl(
    detailEnricher: ((Gson, SourceChannel<AbsXml?>) -> DetailEnricher?)? = null,
    dispatcher: () -> CoroutineDispatcher = { Dispatchers.Default },
) : SourceQueries {

    override val sortResult = SourceChannel<AbsSortXml?>()

    override val listResult = SourceChannel<AbsXml?>()

    override val folderResult = SourceChannel<AbsXml?>()

    override val searchResult = SourceChannel<AbsXml?>()

    override val detailResult = SourceChannel<AbsXml?>()

    override val actionResult = SourceChannel<JSONObject?>()

    override val playResult = SourceChannel<JSONObject?>()

    override val preloadResult = SourceChannel<JSONObject?>()

    private val gson = Gson()

    private val enricher = detailEnricher?.invoke(gson, detailResult)

    private val resultParser = SourceResultParser(gson, searchResult, detailResult, enricher)

    private val listLoader = ListLoader(gson, SourceRuntimeState.extendCache, listResult, resultParser)

    private val folderLoader = ListLoader(gson, SourceRuntimeState.extendCache, folderResult, resultParser)

    private val sortLoader = SortLoader(gson, SourceRuntimeState.extendCache, SourceRuntimeState.sortCache, sortResult, listLoader, resultParser)

    private val detailLoader = DetailLoader(gson, SourceRuntimeState.extendCache, detailResult, resultParser)

    private val searchLoader = SearchLoader(gson, SourceRuntimeState.extendCache, searchResult, resultParser)

    private val playLoader = PlayLoader(gson, SourceRuntimeState.extendCache, playResult, preloadResult)

    private val rootJob = SupervisorJob()

    private val requestScope: CoroutineScope by lazy { CoroutineScope(rootJob + dispatcher()) }

    @Volatile
    private var detailChain = SupervisorJob(rootJob)

    @Volatile
    private var searchChain = SupervisorJob(rootJob)

    override fun getSort(sourceKey: String?, withRec: Boolean) {
        requestScope.launch { sortLoader.getSort(sourceKey, withRec) }
    }

    override fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) {
        AppLog.i("echo--getList-start: key=$sourceKey sort=${sortData?.id} pg=$page")
        requestScope.launch {
            listLoader.getList(sourceKey, sortData, page)
            AppLog.i("echo--getList-done: key=$sourceKey sort=${sortData?.id} pg=$page")
        }
    }

    override fun getFolderList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) {
        AppLog.i("echo--folder-start: key=$sourceKey sort=${sortData?.id} pg=$page")
        requestScope.launch {
            folderLoader.getList(sourceKey, sortData, page)
            AppLog.i("echo--folder-done: key=$sourceKey sort=${sortData?.id} pg=$page")
        }
    }

    override fun getDetail(sourceKey: String?, urlid: String, fallback: Boolean, requestToken: Int?) {
        requestScope.launch(detailChain) { detailLoader.getDetail(sourceKey, urlid, fallback, requestToken) }
    }

    override fun invalidateDetail(sourceKey: String?, urlid: String) {
        detailLoader.invalidate(sourceKey, urlid)
    }

    override fun cancelDetail() {
        detailChain.cancel()
        detailChain = SupervisorJob(rootJob)
    }

    override fun getSearch(sourceKey: String?, wd: String?, searchToken: String?) {
        requestScope.launch(searchChain) { searchLoader.getSearch(sourceKey, wd, searchToken) }
    }

    override fun cancelSearch() {
        searchChain.cancel()
        searchChain = SupervisorJob(rootJob)
    }

    override fun getPlay(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) {
        playLoader.getPlay(sourceKey, playFlag, progressKey, url, subtitleKey)
    }

    override fun getPlayForPreload(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?) {
        playLoader.getPlayForPreload(sourceKey, playFlag, progressKey, url, subtitleKey)
    }

    override fun cancelPlayRequest() {
        playLoader.cancelPlayRequest()
    }

    override fun action(sourceKey: String?, action: String?) {
        AppLog.d("SourceViewModel", "action key=" + sourceKey.orEmpty() + " action=" + action.orEmpty())
        val sourceBean = SourceRegistry.get().source(sourceKey)
        if (sourceBean == null || action == null) {
            actionResult.postValue(null)
            return
        }
        if (sourceBean.type == 3) {
            SourceHelper.SPIDER_POOL.execute {
                try {
                    val json = SourceRegistry.get().spider(sourceBean)?.action(action)
                    actionResult.postValue(if (json.isNullOrEmpty()) null else JSONObject(json))
                } catch (th: Throwable) {
                    AppLog.e("SourceViewModel", th)
                    actionResult.postValue(null)
                }
            }
        } else {
            actionResult.postValue(null)
        }
    }

    override fun checkThunder(data: AbsXml, index: Int) {
        enricher?.checkThunder(data, index)
    }
}
