package com.github.avbox.osc.platform

import android.content.Context
import android.os.Environment
import android.util.Log

import com.github.avbox.osc.BuildConfig
import com.github.avbox.shared.core.AppFiles
import com.github.avbox.shared.core.KeyValueStore
import com.github.avbox.shared.core.Logger
import com.github.avbox.shared.core.PlatformEnv
import com.tencent.mmkv.MMKV

class AndroidPlatformEnv private constructor(
    override val files: AppFiles,
    override val store: KeyValueStore,
    override val logger: Logger,
    override val smallestWidthDp: Int,
) : PlatformEnv {

    companion object {
        private const val MMKV_ID = "avbox_kv"

        @JvmStatic
        fun install(context: Context) {
            val app = context.applicationContext ?: context
            MMKV.initialize(app)
            val env = AndroidPlatformEnv(
                files = AndroidFiles(app),
                store = MmkvStore(MMKV.mmkvWithID(MMKV_ID, MMKV.SINGLE_PROCESS_MODE)),
                logger = LogcatLogger(),
                smallestWidthDp = app.resources.configuration.smallestScreenWidthDp,
            )
            PlatformEnv.install(env)
        }
    }
}

private class AndroidFiles(context: Context) : AppFiles {

    private val app = context.applicationContext ?: context

    override val filesDir: String get() = app.filesDir.absolutePath
    override val cacheDir: String get() = app.cacheDir.absolutePath
    override val externalFilesDir: String? get() = app.getExternalFilesDir(null)?.absolutePath
    override val externalCacheDir: String? get() = app.externalCacheDir?.absolutePath
    override val externalStorageRoot: String get() = Environment.getExternalStorageDirectory().absolutePath
}

private class MmkvStore(private val mmkv: MMKV) : KeyValueStore {

    override fun encode(key: String, value: String): Boolean = mmkv.encode(key, value)

    override fun decodeString(key: String): String? = mmkv.decodeString(key)

    override fun containsKey(key: String): Boolean = mmkv.containsKey(key)

    override fun removeValueForKey(key: String) {
        mmkv.removeValueForKey(key)
    }

    override fun allKeys(): Array<String>? = mmkv.allKeys()
}

private class LogcatLogger : Logger {

    override val debug: Boolean get() = BuildConfig.DEBUG

    override fun i(msg: String?) {
        Log.i(TAG, "" + msg)
    }

    override fun d(msg: String?) {
        Log.d(TAG, "" + msg)
    }

    override fun d(tag: String?, msg: String?) {
        Log.d(TAG, tag + ": " + msg)
    }

    override fun e(msg: String?) {
        Log.e(TAG, "" + msg)
    }

    override fun e(msg: String?, tr: Throwable?) {
        Log.e(TAG, "" + msg, tr)
    }

    override fun e(tag: String?, msg: String?, tr: Throwable?) {
        Log.e(TAG, tag + ": " + msg, tr)
    }

    companion object {
        private const val TAG = "TVBox-runtime"
    }
}
