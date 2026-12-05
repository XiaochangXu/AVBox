package com.github.avbox.osc.api

import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.KVKeys
import com.github.avbox.osc.util.net.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object SearchDiscoveryApi {

    private const val TAG = "SearchDiscoveryApi"

    private const val DOUBAN_HOT_URL =
        "https://movie.douban.com/j/new_search_subjects?sort=U&range=0,10&tags=&playable=1&start=0&year_range="

    private const val DOUBAN_REFERER = "https://movie.douban.com/"

    private const val HOT_SEARCH_LIMIT = 20

    private const val SUGGEST_URL = "https://suggest.video.iqiyi.com/?if=mobile&key="

    private const val SUGGEST_LIMIT = 20

    private const val SUGGEST_TIMEOUT_MS = 2_000L

    private const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

    suspend fun hotSearch(userAgent: String = DEFAULT_UA): List<String> = withContext(Dispatchers.IO) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date())
        val cached = KV.get(KVKeys.HOME_HOT, "")
        if (KV.get(KVKeys.HOME_HOT_DAY, "") == today && cached.isNotEmpty()) {
            val titles = parseHotTitles(cached)
            if (titles.isNotEmpty()) return@withContext titles
        }
        val year = Calendar.getInstance().get(Calendar.YEAR)
        try {
            val body = Http.get(DOUBAN_HOT_URL + year + "," + year) {
                headers("User-Agent", userAgent)
                headers("Referer", DOUBAN_REFERER)
            }
            val titles = parseHotTitles(body)
            if (titles.isNotEmpty()) {
                KV.put(KVKeys.HOME_HOT, body)
                KV.put(KVKeys.HOME_HOT_DAY, today)
            }
            titles
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLog.d(TAG, "hot search request failed")
            parseHotTitles(KV.get(KVKeys.HOME_HOT, ""))
        }
    }

    suspend fun suggest(text: String): List<String> {
        val key = text.trim()
        if (key.isEmpty()) return emptyList()
        val body = withTimeoutOrNull(SUGGEST_TIMEOUT_MS) {
            try {
                Http.once(SUGGEST_URL + URLEncoder.encode(key, "UTF-8").replace("+", "%20"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        } ?: return emptyList()
        return withContext(Dispatchers.IO) { parseSuggest(body) }
    }

    private fun parseHotTitles(json: String): List<String> = try {
        val arr = JSONObject(json).optJSONArray("data") ?: return emptyList()
        (0 until minOf(arr.length(), HOT_SEARCH_LIMIT))
            .mapNotNull { arr.optJSONObject(it)?.optString("title")?.takeIf { title -> title.isNotEmpty() } }
    } catch (e: Throwable) {
        emptyList()
    }

    private fun parseSuggest(json: String): List<String> = try {
        val arr = JSONObject(json).optJSONArray("data") ?: return emptyList()
        (0 until minOf(arr.length(), SUGGEST_LIMIT)).mapNotNull { i ->
            val item = arr.optJSONObject(i) ?: return@mapNotNull null
            val name = item.optString("name")
            val title = item.optString("title")
            when {
                name.isNotEmpty() -> name
                title.isNotEmpty() -> title
                else -> null
            }
        }
    } catch (e: Throwable) {
        emptyList()
    }
}
