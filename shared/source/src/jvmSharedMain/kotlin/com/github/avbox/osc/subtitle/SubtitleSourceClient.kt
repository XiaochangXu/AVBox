package com.github.avbox.osc.subtitle

import com.github.avbox.osc.bean.SourceSubtitle
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.net.Http

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import org.jsoup.Jsoup

import java.io.File
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

import okhttp3.OkHttpClient
import okhttp3.Request

class SubtitleSearchPage(val items: List<SourceSubtitle>, val pagesTotal: Int)

object SubtitleSourceClient {

    private const val TAG = "SubtitleSourceClient"

    private const val ASSRT_HOST = "https://assrt.net"

    private const val SEARCH_URL = "https://secure.assrt.net/sub/"

    private const val REFERER = "https://secure.assrt.net"

    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/94.0.4606.54 Safari/537.36"

    private val SUBTITLE_EXTENSIONS = arrayOf(".srt", ".ass", ".stl", ".ttml")

    private val FILE_ONCLICK = Pattern.compile("onthefly\\(\"(\\d+)\",\"(\\d+)\",\"([\\s\\S]*)\"\\)")

    private val ILLEGAL_NAME = Regex("[\\\\/:*?\"<>|]")

    suspend fun search(title: String?, page: Int): SubtitleSearchPage? {
        return try {
            val content = Http.get(SEARCH_URL) {
                params("searchword", title)
                params("sort", "rank")
                params("page", page.toString())
                params("no_redir", "1")
            }
            withContext(Dispatchers.IO) {
                parseSearchPage(content, title, page)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (th: Throwable) {
            AppLog.e(TAG, th)
            null
        }
    }

    suspend fun files(release: SourceSubtitle): Result<List<SourceSubtitle>?> {
        val url = release.url
        if (url.isNullOrBlank()) return Result.success(null)
        return try {
            val content = Http.get(url)
            Result.success(withContext(Dispatchers.IO) { parseFiles(content) })
        } catch (e: CancellationException) {
            throw e
        } catch (th: Throwable) {
            AppLog.e(TAG, th)
            Result.failure(th)
        }
    }

    suspend fun resolveDownloadUrl(subtitle: SourceSubtitle): String? {
        val url = subtitle.url ?: return null
        return requestLocation(url)
    }

    suspend fun download(subtitle: SourceSubtitle, directory: File, fileNameHint: String? = null): File? {
        val url = subtitle.url ?: return null
        return try {
            val target = requestLocation(url) ?: url
            val raw = Http.getRaw(target) {
                headers("Referer", REFERER)
                headers("User-Agent", UA)
            }
            if (raw.body.isEmpty() || looksLikeHtml(raw.body)) return null
            val headerName = fileNameFromDisposition(raw.headers["content-disposition"])
            val name = buildFileName(headerName ?: fileNameHint, subtitle.name, target)
            withContext(Dispatchers.IO) {
                directory.mkdirs()
                val file = File(directory, name)
                file.writeBytes(raw.body)
                file
            }
        } catch (e: CancellationException) {
            throw e
        } catch (th: Throwable) {
            AppLog.e(TAG, th)
            null
        }
    }

    private fun parseSearchPage(content: String, title: String?, page: Int): SubtitleSearchPage {
        val doc = Jsoup.parse(content)
        val items = doc.select(".resultcard .sublist_box_title a.introtitle")
        val data = ArrayList<SourceSubtitle>()
        for (item in items) {
            val subtitleTitle = item.attr("title")
            val href = item.attr("href")
            if (href.isEmpty() || !containsSearchWord(subtitleTitle, title)) continue
            val one = SourceSubtitle()
            one.name = subtitleTitle
            one.url = ASSRT_HOST + href
            one.isZip = true
            data.add(one)
        }
        val pages = doc.select(".pagelinkcard a")
        val pagesTotal = if (pages.isEmpty()) {
            -1
        } else {
            val parts = pages.last()?.text()?.split("/", limit = 2).orEmpty()
            if (parts.size == 2 && parts[1].isNotEmpty()) parts[1].trim().toIntOrNull() ?: -1 else -1
        }
        AppLog.d(TAG, "search page=$page items=${data.size} pages=$pagesTotal")
        return SubtitleSearchPage(data, pagesTotal)
    }

    private fun parseFiles(content: String): List<SourceSubtitle>? {
        val doc = Jsoup.parse(content)
        val data = ArrayList<SourceSubtitle>()
        val items = doc.select("#detail-filelist .waves-effect")
        if (items.isNotEmpty()) {
            for (item in items) {
                val onclick = item.attr("onclick")
                if (onclick.isEmpty()) continue
                val matcher = FILE_ONCLICK.matcher(onclick)
                if (!matcher.find()) continue
                val fileName = matcher.group(3) ?: continue
                if (!isSupportedSubtitleFile(fileName)) continue
                val downloadUrl = String.format(
                    "https://secure.assrt.net/download/%s/-/%s/%s",
                    matcher.group(1),
                    matcher.group(2),
                    matcher.group(3),
                )
                val one = SourceSubtitle()
                val name = item.selectFirst("#filelist-name")
                one.name = if (name == null) fileName else name.text()
                one.url = downloadUrl
                one.isZip = false
                data.add(one)
            }
            return data
        }
        val item = doc.selectFirst(".download a#btn_download") ?: return null
        val href = item.attr("href")
        if (href.isEmpty() || !isSupportedSubtitleFile(href)) return null
        val one = SourceSubtitle()
        one.name = decodeSafe(href.substring(href.lastIndexOf("/") + 1))
        one.url = ASSRT_HOST + href
        one.isZip = false
        data.add(one)
        return data
    }

    private suspend fun requestLocation(url: String): String? {
        return withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Referer", REFERER)
                .addHeader("User-Agent", UA)
                .build()
            try {
                client().newCall(request).execute().use { response ->
                    response.header("location")?.takeIf { it.isNotBlank() }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (th: Throwable) {
                AppLog.e(TAG, th)
                null
            }
        }
    }

    internal fun buildFileName(fileNameHint: String?, subtitleName: String?, url: String): String {
        val path = url.substringBefore('?').substringBefore('#')
        val raw = fileNameHint?.takeIf { it.isNotBlank() }
            ?: subtitleName?.takeIf { it.isNotBlank() }
            ?: path.substringAfterLast('/')
        var name = decodeSafe(raw)
        name = name.substringAfterLast('/').substringAfterLast('\\')
        name = ILLEGAL_NAME.replace(name, "_").trim()
        if (name.isEmpty()) name = "subtitle"
        if (!isSupportedSubtitleFile(name)) {
            val ext = SUBTITLE_EXTENSIONS.firstOrNull { path.lowercase(Locale.ROOT).contains(it) } ?: ".srt"
            name += ext
        }
        return name
    }

    internal fun fileNameFromDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        for (part in header.split(';')) {
            val text = part.trim()
            if (text.startsWith("filename*=", ignoreCase = true)) {
                return decodeSafe(text.substringAfter('=').substringAfter("''").trim().trim('"'))
            }
            if (text.startsWith("filename=", ignoreCase = true)) {
                return decodeSafe(text.substringAfter('=').trim().trim('"'))
            }
        }
        return null
    }

    internal fun looksLikeHtml(body: ByteArray): Boolean {
        val head = String(body, 0, minOf(body.size, 64), Charsets.UTF_8).trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        return head.startsWith("<!doctype", ignoreCase = true) || head.startsWith("<html", ignoreCase = true)
    }

    private fun decodeSafe(value: String): String {
        return try {
            URLDecoder.decode(value, Charsets.UTF_8.name())
        } catch (th: Throwable) {
            value
        }
    }

    private fun containsSearchWord(subtitleTitle: String?, searchWord: String?): Boolean {
        if (subtitleTitle.isNullOrEmpty() || searchWord.isNullOrEmpty()) return false
        return subtitleTitle.lowercase(Locale.ROOT).contains(searchWord.lowercase(Locale.ROOT))
    }

    internal fun isSupportedSubtitleFile(fileName: String?): Boolean {
        if (fileName.isNullOrEmpty()) return false
        val lower = fileName.lowercase(Locale.ROOT)
        return SUBTITLE_EXTENSIONS.any { lower.endsWith(it) }
    }

    private fun client(): OkHttpClient {
        val base = HttpClients.defaultClient ?: OkHttpClient.Builder().build()
        return base.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
