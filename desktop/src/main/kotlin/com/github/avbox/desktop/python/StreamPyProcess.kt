package com.github.avbox.desktop.python

import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit

class StreamPyProcess private constructor(
    private val process: Process,
    private val tag: String,
) : PyProcess {

    private val writer = BufferedWriter(OutputStreamWriter(process.outputStream, Charsets.UTF_8))

    private val reader = BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8))

    private var pump: Thread? = null

    override fun isAlive(): Boolean = process.isAlive

    override fun writeLine(line: String) {
        synchronized(writer) {
            writer.write(line)
            writer.write("\n")
            writer.flush()
        }
    }

    override fun readLine(): String? = reader.readLine()

    override fun close() {
        runCatching { writer.close() }
        runCatching { reader.close() }
        process.destroy()
        if (!process.waitFor(2, TimeUnit.SECONDS)) {
            process.destroyForcibly()
        }
        pump?.interrupt()
    }

    private fun startStderrPump() {
        val thread = Thread({
            try {
                process.errorStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                    if (isNoise(line)) return@forEachLine
                    PyLogLite.d(tag, line)
                }
            } catch (ignored: Throwable) {
                PyLogLite.d(tag, "stderr pump stopped")
            }
        }, "py-stderr")
        thread.isDaemon = true
        thread.start()
        pump = thread
    }

    private fun isNoise(line: String): Boolean =
        line.contains("InsecureRequestWarning") || line.contains("warnings.warn")

    companion object {

        fun spawn(pythonExecutable: File, runnerScript: File, workingDirectory: File, tag: String): PyProcess {
            require(pythonExecutable.isFile) { "python executable missing: " + pythonExecutable.absolutePath }
            require(runnerScript.isFile) { "python runner missing: " + runnerScript.absolutePath }
            val builder = ProcessBuilder(pythonExecutable.absolutePath, runnerScript.absolutePath)
                .directory(workingDirectory)
                .redirectErrorStream(false)
            val process = builder.start()
            val wrapper = StreamPyProcess(process, tag)
            wrapper.startStderrPump()
            return wrapper
        }
    }
}
