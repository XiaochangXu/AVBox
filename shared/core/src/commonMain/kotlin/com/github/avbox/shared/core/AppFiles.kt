package com.github.avbox.shared.core

interface AppFiles {
    val filesDir: String
    val cacheDir: String
    val externalFilesDir: String?
    val externalCacheDir: String?
    val externalStorageRoot: String
}
