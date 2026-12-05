package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsSortXml
import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.MovieSort
import org.json.JSONObject

interface SourceQueries {

    val sortResult: SourceChannel<AbsSortXml?>

    val listResult: SourceChannel<AbsXml?>

    val folderResult: SourceChannel<AbsXml?>

    val searchResult: SourceChannel<AbsXml?>

    val detailResult: SourceChannel<AbsXml?>

    val actionResult: SourceChannel<JSONObject?>

    val playResult: SourceChannel<JSONObject?>

    val preloadResult: SourceChannel<JSONObject?>

    fun getSort(sourceKey: String?, withRec: Boolean)

    fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int)

    fun getFolderList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int)

    fun getDetail(sourceKey: String?, urlid: String, fallback: Boolean, requestToken: Int?)

    fun invalidateDetail(sourceKey: String?, urlid: String) {}

    fun cancelDetail()

    fun getSearch(sourceKey: String?, wd: String?, searchToken: String?)

    fun cancelSearch()

    fun getPlay(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?)

    fun getPlayForPreload(sourceKey: String?, playFlag: String?, progressKey: String?, url: String?, subtitleKey: String?)

    fun cancelPlayRequest()

    fun action(sourceKey: String?, action: String?)

    fun checkThunder(data: AbsXml, index: Int)

    companion object {

        @Volatile
        private var factory: (() -> SourceQueries)? = null

        fun install(provider: () -> SourceQueries) {
            factory = provider
        }

        fun create(): SourceQueries =
            requireNotNull(factory) { "SourceQueries factory is not installed" }.invoke()
    }
}
