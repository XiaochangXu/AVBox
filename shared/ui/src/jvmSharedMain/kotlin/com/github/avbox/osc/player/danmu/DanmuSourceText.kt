package com.github.avbox.osc.player.danmu

import com.github.avbox.osc.net.HttpClients
import com.github.avbox.osc.util.AppLog
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.SocketTimeoutException
import java.net.URI
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

object DanmuSourceText {

    private const val TAG = "DanmuSourceText"

    private const val HTTP_TIMEOUT_MS = 20_000L

    @Volatile
    private var client: OkHttpClient? = null

    @Volatile
    private var unsafeClient: OkHttpClient? = null

    @Volatile
    private var activeCall: Call? = null

    fun cancel() {
        val call = activeCall ?: return
        activeCall = null
        runCatching { call.cancel() }
    }

    fun fetch(input: String?, isCancelled: () -> Boolean = { false }): String {
        val source = input?.trim().orEmpty()
        return when {
            source.isEmpty() -> ""
            source.startsWith("file") -> readFile(source)
            source.startsWith("http") -> fetchHttp(source, isCancelled)
            else -> source
        }
    }

    private fun fetchHttp(url: String, isCancelled: () -> Boolean): String {
        return try {
            request(url, false, isCancelled)
        } catch (e: SocketTimeoutException) {
            if (!isLocalProxy(url)) {
                AppLog.e("echo-danmu load error: timeout")
                return ""
            }
            try {
                AppLog.e("echo-danmu load timeout, retry local proxy")
                request(url, false, isCancelled)
            } catch (th: Throwable) {
                AppLog.e("echo-danmu retry error: " + th.message)
                ""
            }
        } catch (th: Throwable) {
            if (!url.startsWith("https") || !isSslError(th)) {
                AppLog.e("echo-danmu load error: " + th.message)
                return ""
            }
            try {
                AppLog.i("echo-danmu ssl verify failed, retry unsafe ssl")
                request(url, true, isCancelled)
            } catch (retryError: Throwable) {
                AppLog.e("echo-danmu unsafe ssl retry error: " + retryError.message)
                ""
            }
        }
    }

    private fun request(url: String, unsafe: Boolean, isCancelled: () -> Boolean): String {
        if (isCancelled()) return ""
        val call = httpClient(unsafe).newCall(Request.Builder().url(url).get().build())
        activeCall = call
        try {
            call.execute().use { response ->
                if (isCancelled()) return ""
                val bytes = response.body.bytes()
                AppLog.i(
                    "echo-danmu http code: " + response.code
                        + ", encoding: " + response.header("Content-Encoding", "")
                        + ", length: " + bytes.size,
                )
                if (response.code < 200 || response.code > 299) return ""
                return decode(response, bytes)
            }
        } finally {
            if (activeCall === call) activeCall = null
        }
    }

    private fun decode(response: Response, bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        if (looksXml(bytes)) return String(bytes, Charsets.UTF_8)
        val encoding = response.header("Content-Encoding").orEmpty()
        val decoded = when {
            encoding.equals("gzip", true) -> readAll(GZIPInputStream(ByteArrayInputStream(bytes)))
            encoding.equals("deflate", true) -> inflate(bytes)
            else -> bytes
        }
        return String(decoded, Charsets.UTF_8)
    }

    private fun readFile(source: String): String {
        return try {
            val file = localFile(source)
            val text = file.readText()
            AppLog.i("echo-danmu file: " + file.absolutePath + " length=" + text.length)
            text
        } catch (th: Throwable) {
            AppLog.e(TAG, "read file failed: " + source.take(120), th)
            ""
        }
    }

    private fun localFile(source: String): File {
        val uri = runCatching { URI(source) }.getOrNull()
        if (uri != null && uri.scheme == "file") {
            val fromUri = runCatching { File(uri) }.getOrNull()
            if (fromUri != null) return fromUri
        }
        var path = source.removePrefix("file:")
        if (path.startsWith("//")) path = path.substring(2)
        return File(path)
    }

    private fun looksXml(bytes: ByteArray): Boolean {
        for (value in bytes) {
            val ch = (value.toInt() and 0xff).toChar()
            if (Character.isWhitespace(ch)) continue
            return ch == '<'
        }
        return false
    }

    private fun isSslError(th0: Throwable?): Boolean {
        var th = th0
        while (th != null) {
            if (th is SSLException) return true
            th = th.cause
        }
        return false
    }

    private fun isLocalProxy(url: String): Boolean =
        url.startsWith("http://127.0.0.1:") || url.startsWith("http://localhost:")

    private fun inflate(bytes: ByteArray): ByteArray {
        try {
            return readAll(InflaterInputStream(ByteArrayInputStream(bytes)))
        } catch (th: Throwable) {
            val inflater = Inflater(true)
            try {
                return readAll(InflaterInputStream(ByteArrayInputStream(bytes), inflater))
            } finally {
                inflater.end()
            }
        }
    }

    private fun readAll(input: InputStream): ByteArray {
        try {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        } finally {
            input.close()
        }
    }

    private fun httpClient(unsafe: Boolean): OkHttpClient {
        val cached = if (unsafe) unsafeClient else client
        if (cached != null) return cached
        return synchronized(this) {
            val current = if (unsafe) unsafeClient else client
            if (current != null) {
                current
            } else {
                val built = build(unsafe)
                if (unsafe) unsafeClient = built else client = built
                built
            }
        }
    }

    private fun build(unsafe: Boolean): OkHttpClient {
        val base = HttpClients.defaultClient
        val builder = if (base != null) {
            base.newBuilder()
        } else {
            OkHttpClient.Builder()
                .proxySelector(HttpClients.proxySelector())
                .proxyAuthenticator(HttpClients.proxyAuthenticator())
        }
        builder.readTimeout(HTTP_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        builder.writeTimeout(HTTP_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        builder.connectTimeout(HTTP_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        builder.retryOnConnectionFailure(true)
        if (unsafe) {
            val context = SSLContext.getInstance("TLS")
            context.init(null, arrayOf<TrustManager>(TRUST_ALL), null)
            builder.sslSocketFactory(context.socketFactory, TRUST_ALL)
            builder.hostnameVerifier(TRUST_ALL_HOSTNAME)
        }
        return builder.build()
    }

    private val TRUST_ALL: X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit

        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val TRUST_ALL_HOSTNAME: HostnameVerifier = HostnameVerifier { _, _ -> true }
}
