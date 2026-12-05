package com.github.avbox.desktop

import com.github.avbox.shared.core.PlatformEnv
import java.io.File

class DesktopNodeRuntime(
    val nodeExecutable: File,
    val cacheRoot: File,
    val logDir: File,
) {

    fun isAvailable(): Boolean = nodeExecutable.isFile

    companion object {

        fun fromEnvironment(root: File = repositoryRoot()): DesktopNodeRuntime {
            val configured = System.getenv("AVBOX_NODE")?.takeIf { it.isNotEmpty() }?.let { File(it) }
            val executable = configured
                ?: File(root, "desktop/runtime/node/node.exe").takeIf { it.isFile }
                ?: File(root, "runtime/node/node.exe")
            val cacheDir = runCatching { PlatformEnv.current().files.cacheDir }.getOrNull()
            val dataRoot = cacheDir?.let { File(it).parentFile }
                ?: File(System.getProperty("user.home") ?: ".", ".avbox")
            return DesktopNodeRuntime(
                nodeExecutable = executable,
                cacheRoot = File(dataRoot, "cache/node"),
                logDir = File(dataRoot, "logs"),
            )
        }

        private fun repositoryRoot(): File {
            val configured = System.getenv("AVBOX_REPO_ROOT")
            if (!configured.isNullOrEmpty()) return File(configured)
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            while (dir != null) {
                if (File(dir, "desktop/runtime/node/node.exe").isFile) return dir
                if (File(dir, "runtime/node/node.exe").isFile) return dir
                dir = dir.parentFile
            }
            return File(System.getProperty("user.dir") ?: ".")
        }
    }
}
