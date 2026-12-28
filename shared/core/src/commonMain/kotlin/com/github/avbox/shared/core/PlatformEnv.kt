package com.github.avbox.shared.core

interface PlatformEnv {
    val files: AppFiles
    val store: KeyValueStore
    val logger: Logger
    val smallestWidthDp: Int

    companion object {
        @Volatile
        private var installed: PlatformEnv? = null

        fun install(env: PlatformEnv) {
            installed = env
        }

        fun isInstalled(): Boolean = installed != null

        fun current(): PlatformEnv = requireNotNull(installed) { "platform env not installed" }
    }
}
