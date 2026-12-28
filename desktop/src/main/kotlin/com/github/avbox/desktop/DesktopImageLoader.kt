package com.github.avbox.desktop

import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.CoilBridge
import com.github.avbox.osc.util.VodPicHeaders
import com.github.avbox.shared.core.PlatformEnv
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Path.Companion.toPath
import java.io.File
import java.net.URLDecoder

internal object DesktopImageLoader {

    private const val DISK_CACHE_DIR = "image"

    private const val DISK_CACHE_MAX_BYTES = 512L * 1024 * 1024

    private const val LEGACY_DISK_CACHE_DIR = "coil3_disk_cache"

    private val fallback = OkHttpClient()

    private var cachedBase: OkHttpClient? = null

    private var cachedPic: OkHttpClient? = null

    @Volatile
    private var loader: ImageLoader? = null

    fun install() {
        SingletonImageLoader.setSafe { context ->
            val created = ImageLoader.Builder(context)
                .components {
                    add(CoilBridge.okhttpFetcher { picClient() })
                    add(DesktopSmoothImageDecoder.Factory())
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(cacheRoot(), DISK_CACHE_DIR).absolutePath.toPath())
                        .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                        .build()
                }
                .build()
            loader = created
            created
        }
    }

    fun clearDiskCache() {
        runCatching { loader?.diskCache?.clear() }
            .onFailure { AppLog.e("DesktopImageLoader", "disk cache clear failed", it) }
        runCatching { legacyDiskCacheDir()?.deleteRecursively() }
    }

    fun legacyDiskCacheSize(): Long {
        val dir = legacyDiskCacheDir() ?: return 0L
        return if (dir.isDirectory) treeSize(dir) else 0L
    }

    private fun cacheRoot(): File =
        File(PlatformEnv.current().files.cacheDir).apply { mkdirs() }

    private fun legacyDiskCacheDir(): File? =
        System.getProperty("java.io.tmpdir")?.let { File(it, LEGACY_DISK_CACHE_DIR) }

    private fun treeSize(file: File): Long {
        if (file.isFile) return file.length()
        val children = file.listFiles() ?: return 0L
        return children.sumOf { treeSize(it) }
    }

    fun picClient(): OkHttpClient {
        val base = HttpClients.defaultClient ?: fallback
        synchronized(this) {
            val existing = cachedPic
            if (existing != null && cachedBase === base) return existing
            val created = base.newBuilder()
                .addInterceptor(VodPicHeaders.interceptor)
                .addInterceptor(hotlinkInterceptor)
                .build()
            cachedBase = base
            cachedPic = created
            return created
        }
    }

    private val hotlinkInterceptor = Interceptor { chain ->
        val original = chain.request()
        val request = unwrapBrokenImageProxy(original) ?: original
        val referer = refererOf(request.url.host)
        if (referer == null) {
            chain.proceed(request)
        } else {
            val builder = request.newBuilder()
            if (request.header("Referer") == null) builder.header("Referer", referer)
            if (request.header("User-Agent") == null) builder.header("User-Agent", BROWSER_UA)
            chain.proceed(builder.build())
        }
    }

    internal fun unwrapBrokenImageProxy(request: Request): Request? {
        val url = request.url
        if (url.host !in LOCAL_PROXY_HOSTS || url.encodedPath != "/imageProxy") return null
        val once = url.queryParameter("url") ?: return null
        if (once.startsWithHttpScheme()) return null
        val twice = decodePercent(once)?.takeIf { it.startsWithHttpScheme() } ?: return null
        return runCatching { request.newBuilder().url(twice).build() }.getOrNull()
    }

    private fun String.startsWithHttpScheme(): Boolean =
        startsWith("http://", ignoreCase = true) || startsWith("https://", ignoreCase = true)

    private fun decodePercent(value: String): String? =
        runCatching { URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrNull()

    internal fun refererOf(host: String): String? = when {
        host == "doubanio.com" || host.endsWith(".doubanio.com") -> "https://movie.douban.com/"
        else -> null
    }

    internal fun userAgentFor(host: String): String? = if (refererOf(host) != null) BROWSER_UA else null

    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val LOCAL_PROXY_HOSTS = setOf("127.0.0.1", "localhost")
}
