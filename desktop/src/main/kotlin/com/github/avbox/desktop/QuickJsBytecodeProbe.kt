package com.github.avbox.desktop

import com.github.avbox.osc.util.AppLog

import java.io.File
import java.util.concurrent.TimeUnit

object QuickJsBytecodeProbe {

    fun verify(siteKey: String, api: String, extend: String?): Boolean {
        val classpath = System.getProperty("java.class.path").orEmpty()
        if (classpath.isEmpty()) return false
        val java = javaExecutable() ?: return false
        val args = ArrayList<String>(8)
        args.add("-cp")
        args.add(classpath)
        args.add(QuickJsProbeMain::class.java.name)
        args.add(siteKey)
        args.add(api)
        if (!extend.isNullOrEmpty()) args.add(extend)
        return try {
            val process = ProcessBuilder(commandOf(java, args)).redirectErrorStream(true).start()
            val finished = process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                AppLog.i("js bytecode probe timeout: $api")
                return false
            }
            val output = process.inputStream.bufferedReader().readText()
            val code = process.exitValue()
            if (code != 0) AppLog.i("js bytecode probe exit=$code: $api $output".trim())
            code == 0
        } catch (th: Throwable) {
            AppLog.e("QuickJsBytecodeProbe", th)
            false
        }
    }

    private fun commandOf(java: String, args: List<String>): List<String> {
        val length = java.length + args.sumOf { it.length + 3 }
        if (length <= MAX_COMMAND_LENGTH) return listOf(java) + args
        val argFile = File.createTempFile("avbox-js-probe-", ".args")
        argFile.deleteOnExit()
        argFile.writeText(args.joinToString("\n"))
        return listOf(java, "@" + argFile.absolutePath)
    }

    private fun javaExecutable(): String? {
        val home = System.getProperty("java.home").orEmpty()
        if (home.isEmpty()) return null
        val name = if (System.getProperty("os.name").orEmpty().lowercase().contains("win")) "java.exe" else "java"
        val file = File(File(home, "bin"), name)
        return if (file.isFile) file.absolutePath else "java"
    }

    private const val TIMEOUT_SECONDS = 60L

    private const val MAX_COMMAND_LENGTH = 24_000
}
