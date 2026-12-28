package com.whl.quickjs.wrapper

import java.io.File

object QuickJsNative {

    private const val LIBRARY_FILE_NAME = "quickjs-android-wrapper.dll"

    @Volatile
    private var loaded = false

    fun isLoaded(): Boolean = loaded

    fun libraryFile(): File? {
        val explicit = System.getenv("AVBOX_QUICKJS")
        val candidates = buildList {
            if (!explicit.isNullOrBlank()) add(File(explicit))
            add(File("runtime/quickjs/$LIBRARY_FILE_NAME"))
            add(File("desktop/runtime/quickjs/$LIBRARY_FILE_NAME"))
            val appHome = appHome()
            if (appHome != null) {
                add(File(appHome, "runtime/quickjs/$LIBRARY_FILE_NAME"))
                add(File(appHome, "app/runtime/quickjs/$LIBRARY_FILE_NAME"))
            }
        }
        return candidates.firstOrNull { it.isFile }
    }

    private fun appHome(): File? {
        val home = System.getProperty("java.home").orEmpty()
        if (home.isEmpty()) return null
        return File(home).parentFile
    }

    @Synchronized
    fun load(): Boolean {
        if (loaded) return true
        val file = libraryFile() ?: return false
        System.load(file.absolutePath)
        loaded = true
        return true
    }
}
