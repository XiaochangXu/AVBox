package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsXml
import com.github.avbox.osc.bean.Movie
import com.github.avbox.osc.bean.MovieSort
import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.BoundedCall
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.nio.charset.Charset
import java.util.ArrayList
import java.util.Base64
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap

class ListLoader(
    private val gson: Gson,
    private val extendCache: ConcurrentHashMap<String, String>,
    private val listResult: SourceChannel<AbsXml?>,
    private val resultParser: SourceResultParser,
) {

    suspend fun getList(sourceKey: String?, sortData: MovieSort.SortData?, page: Int) {
        if (sortData == null) {
            AppLog.i("echo-getList-sortData-null")
            listResult.postValue(null)
            return
        }
        val sourceBean = SourceRegistry.get().source(sourceKey)
        if (sourceBean == null) {
            AppLog.i("echo--getList-source-missing:$sourceKey sort=${sortData.id} pg=$page")
            listResult.postValue(null)
            return
        }
        val type = sourceBean.type
        if (type == 3) {
            listFromSpider(sourceBean, sortData, page)
        } else if (type == 0 || type == 1) {
            listFromApi(sourceBean, sortData, page)
        } else if (type == 4) {
            listFromExtendedApi(sourceBean, sortData, page)
        } else {
            listResult.postValue(null)
        }
    }

    private suspend fun listFromSpider(sourceBean: SourceBean, sortData: MovieSort.SortData, page: Int) {
        val json = withContext(Dispatchers.IO) {
            BoundedCall.call(Callable<String?> {
                SourceRegistry.get().spider(sourceBean)?.category(sortData.id, page.toString(), true, sortData.filterSelect)
            }, SourceRuntimeState.timeoutSeconds(sourceBean) * 1000L, "echo--getList--" + sourceBean.key)
        }
        if (json != null) {
            withContext(Dispatchers.IO) { resultParser.json(listResult, json, sourceBean.key) }
        } else {
            AppLog.i("echo--list-spider-null:" + sourceBean.key + " sort=" + sortData.id + " pg=" + page)
            listResult.postValue(null)
        }
    }

    private suspend fun listFromApi(sourceBean: SourceBean, sortData: MovieSort.SortData, page: Int) {
        val type = sourceBean.type

        try {
            val body = SourceHelper.siteGet(sourceBean) {
                params("ac", if (type == 0) "videolist" else "detail")
                params("t", sortData.id)
                params("pg", page.toString())
                params(sortData.filterSelect)
                params(
                    "f",
                    if (sortData.filterSelect.isEmpty()) ""
                    else JSONObject(sortData.filterSelect).toString()
                )
            }
            withContext(Dispatchers.IO) {
                if (type == 0) {
                    resultParser.xml(listResult, body, sourceBean.key)
                } else {
                    resultParser.json(listResult, body, sourceBean.key)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.i(
                "echo--list-api-error:" + sourceBean.key + " t=" + sortData.id + " pg=" + page
                    + " ex=" + e
            )
            listResult.postValue(null)
        }
    }

    private suspend fun listFromExtendedApi(sourceBean: SourceBean, sortData: MovieSort.SortData, page: Int) {

        var ext = ""
        val extend = withContext(Dispatchers.IO) {
            SourceHelper.getFixUrl(extendCache, gson, sourceBean.ext, sourceBean.playTimeoutSeconds().toLong())
        }
        if (sortData.filterSelect.size > 0) {
            try {
                val selectExt = JSONObject(sortData.filterSelect).toString()
                ext = Base64.getEncoder().encodeToString(selectExt.toByteArray(Charsets.UTF_8))
            } catch (e: Exception) {
                AppLog.e("SourceViewModel", e)
            }
        } else {
            ext = Base64.getEncoder().encodeToString("{}".toByteArray(Charset.defaultCharset()))
        }

        try {
            val body = SourceHelper.siteGet(sourceBean) {
                params("ac", "detail")
                params("filter", "true")
                params("t", sortData.id)
                params("pg", page.toString())
                params("ext", ext)
                if (extend != null && extend.isNotEmpty()) {
                    params("extend", extend)
                }
            }
            withContext(Dispatchers.IO) { resultParser.json(listResult, body, sourceBean.key) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.i(
                "echo--list-ext-error:" + sourceBean.key + " t=" + sortData.id + " pg=" + page
                    + " ex=" + e
            )
            listResult.postValue(null)
        }
    }

    suspend fun homeRecList(sourceBean: SourceBean, ids: ArrayList<String?>?): MutableList<Movie.Video>? {
        val type = sourceBean.type
        if (type == 3) {
            val sortJson = withContext(Dispatchers.IO) {
                BoundedCall.call(Callable<String?> {
                    SourceRegistry.get().spider(sourceBean)?.homeVideo()
                }, SourceRuntimeState.timeoutSeconds(sourceBean) * 1000L, "echo--homeRecList--" + sourceBean.key)
            }
            if (sortJson == null) return null
            return withContext(Dispatchers.IO) { resultParser.json(null, sortJson, sourceBean.key)?.movie?.videoList }
        }
        if (type == 0 || type == 1) {
            try {
                val body = SourceHelper.siteGet(sourceBean) {
                    params("ac", if (sourceBean.type == 0) "videolist" else "detail")
                    params("ids", ids.orEmpty().joinToString(","))
                }
                return withContext(Dispatchers.IO) {
                    val absXml = if (sourceBean.type == 0) {
                        resultParser.xml(null, body, sourceBean.key)
                    } else {
                        resultParser.json(null, body, sourceBean.key)
                    }
                    absXml?.movie?.videoList
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return null
            }
        }
        return null
    }
}
