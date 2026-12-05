package com.github.avbox.desktop

import com.github.avbox.desktop.python.StreamPyProcess
import com.github.avbox.shared.core.PlatformEnv
import java.io.File

class DesktopPyRuntime(
    val pythonExecutable: File,
    val runnerScript: File,
    val workingDirectory: File,
    val pluginRoot: File,
    val pluginCacheDir: File,
    val cacheServerRoot: File,
) {

    fun isAvailable(): Boolean = pythonExecutable.isFile && runnerScript.isFile

    fun launcher(): PyProcessLauncher = PyProcessLauncher {
        StreamPyProcess.spawn(pythonExecutable, runnerScript, workingDirectory, DesktopPyProcess.TAG)
    }

    fun cacheServer(): DesktopCacheServer = DesktopCacheServer(cacheServerRoot)

    fun createProcess(sites: () -> List<Map<String, Any?>>): DesktopPyProcess {
        return DesktopPyProcess(launcher(), pluginCacheDir, pluginRoot, sites, cacheServer())
    }

    companion object {

        fun fromEnvironment(root: File = repositoryRoot()): DesktopPyRuntime {
            val pythonHome = File(root, "desktop/runtime/cpython")
            val runner = File(root, "pyramid/src/python/desktop_runner.py")
            val python = System.getenv("AVBOX_PYTHON")?.takeIf { it.isNotEmpty() }?.let { File(it) }
                ?: File(pythonHome, "python.exe")
            val runnerScript = System.getenv("AVBOX_PY_RUNNER")?.takeIf { it.isNotEmpty() }?.let { File(it) }
                ?: runner
            val workingDirectory = runnerScript.parentFile ?: root
            val dataRoot = writableDataRoot(root)
            return DesktopPyRuntime(
                pythonExecutable = python,
                runnerScript = runnerScript,
                workingDirectory = workingDirectory,
                pluginRoot = File(workingDirectory, "plugin"),
                pluginCacheDir = File(dataRoot, "py/pycache"),
                cacheServerRoot = File(dataRoot, "py/cache"),
            )
        }

        private fun writableDataRoot(root: File): File =
            if (PlatformEnv.isInstalled()) File(PlatformEnv.current().files.filesDir) else root

        private fun repositoryRoot(): File {
            val configured = System.getenv("AVBOX_REPO_ROOT")
            if (!configured.isNullOrEmpty()) return File(configured)
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            while (dir != null) {
                if (File(dir, "pyramid/src/python/desktop_runner.py").isFile) return dir
                dir = dir.parentFile
            }
            return File(System.getProperty("user.dir") ?: ".")
        }
    }
}
