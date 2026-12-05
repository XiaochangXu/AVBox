package com.github.avbox.osc.util

import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okio.Path.Companion.toPath
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Dns
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request

object VodImages {

    @Volatile
    @JvmStatic
    var dnsProvider: (() -> Dns?)? = null

    private const val DISK_CACHE_DIR = "image"
    private const val DISK_CACHE_MAX_BYTES = 128L * 1024 * 1024
    private const val LEGACY_DISK_CACHE_DIR = "coil3_disk_cache"
    private const val LEGACY_HTTP_CACHE_PREFIX = "pic_http_cache"
    private const val DOUBAN_SMALL_POSTER = "/s_ratio_poster/"
    private const val DOUBAN_LARGE_POSTER = "/l_ratio_poster/"

    @Volatile
    private var cachedPic: OkHttpClient? = null

    @Volatile
    private var cachedDns: Dns? = null

    private val picCallFactory = object : Call.Factory {
        override fun newCall(request: Request): Call = picClient().newCall(request)
    }

    fun init() {
        SingletonImageLoader.setSafe { appContext ->
            ImageLoader.Builder(appContext)
                .components {
                    add(OkHttpNetworkFetcherFactory(picCallFactory))
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(appContext.cacheDir, DISK_CACHE_DIR).absolutePath.toPath())
                        .maximumMaxSizeBytes(DISK_CACHE_MAX_BYTES)
                        .build()
                }
                .crossfade(true)
                .build()
        }
    }

    fun resetPicCache() {
        synchronized(this) {
            releasePicCache(cachedPic)
            cachedPic = null
            cachedDns = null
        }
    }

    fun clearDiskCache() {
        val context = AppContextHolder.context()
        if (context != null) {
            runCatching { SingletonImageLoader.get(context).diskCache?.clear() }
                .onFailure { AppLog.e("VodImages", "disk cache clear failed", it) }
            runCatching { sweepTempFiles(File(context.cacheDir, DISK_CACHE_DIR)) }
                .onFailure { AppLog.e("VodImages", "temp cache sweep failed", it) }
        }
        purgeLegacyDiskCaches()
    }

    fun purgeLegacyDiskCaches() {
        runCatching { legacyDiskCacheDir()?.deleteRecursively() }
        val context = AppContextHolder.context() ?: return
        runCatching {
            context.cacheDir.listFiles()
                ?.filter { it.name.startsWith(LEGACY_HTTP_CACHE_PREFIX) }
                ?.forEach { it.deleteRecursively() }
        }
    }

    private fun legacyDiskCacheDir(): File? =
        System.getProperty("java.io.tmpdir")?.let { File(it, LEGACY_DISK_CACHE_DIR) }

    private fun releasePicCache(client: OkHttpClient?) {
        try {
            client?.dispatcher?.cancelAll()
            client?.connectionPool?.evictAll()
        } catch (e: Exception) {
            AppLog.e("VodImages", e)
        }
    }

    private fun picClient(): OkHttpClient {
        val currentDns = dnsProvider?.invoke()
        synchronized(this) {
            val existing = cachedPic
            if (existing != null && cachedDns === currentDns) return existing
            releasePicCache(existing)
            val created = OkHttpClient.Builder()
                .apply { if (currentDns != null) dns(currentDns) }
                .addInterceptor(picHeaderInterceptor)
                .addNetworkInterceptor(picForceCacheInterceptor)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build()
            cachedDns = currentDns
            cachedPic = created
            return created
        }
    }

    private val picForceCacheInterceptor = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        val cc = response.header("Cache-Control")
        if (cc != null && (cc.contains("no-store") || cc.contains("no-cache") || cc.contains("max-age=0"))) {
            response.newBuilder()
                .removeHeader("Cache-Control")
                .removeHeader("Pragma")
                .header("Cache-Control", "public, max-age=604800")
                .build()
        } else {
            response
        }
    }

    private val picHeaderInterceptor = Interceptor { chain ->
        val request = chain.request()
        val parsed = parseVodPicUrl(request.url.toString())
        if (parsed == null) {
            chain.proceed(request)
        } else {
            val (url, headers) = parsed
            val newRequest = request.newBuilder().url(url).apply {
                headers.forEach { (k, v) -> header(k, v) }
            }.build()
            chain.proceed(newRequest)
        }
    }

    private fun parseVodPicUrl(raw: String): Pair<String, Map<String, String>>? = VodPicHeaders.parse(raw)

    fun largePosterUrl(raw: String?): String? = doubanLargePosterUrl(raw)
}

internal fun sweepTempFiles(dir: File) {
    dir.listFiles()?.forEach { if (it.isFile && it.name.endsWith(".tmp")) it.delete() }
}
