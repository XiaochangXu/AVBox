package com.github.avbox.desktop

import com.github.avbox.shared.core.PlatformEnv
import java.io.File
import java.io.Writer
import java.util.Locale

internal object DesktopLogFiles {

    fun appLog(): File = File(logDir(), "desktop.log")

    fun crashLog(): File = File(PlatformEnv.current().files.filesDir, "crash.log")

    private fun logDir(): File = File(File(PlatformEnv.current().files.filesDir).parentFile, "logs")
}

internal object DesktopLogReader {

    private const val MAX_LINES = 3000

    fun snapshot(): Snapshot {
        val app = DesktopLogFiles.appLog()
        val crash = DesktopLogFiles.crashLog()
        val appLines = app.tailLines(MAX_LINES)
        val crashLines = crash.tailLines(MAX_LINES)
        val summary = app.summaryText() + "    " + crash.summaryText()
        if (appLines.isEmpty() && crashLines.isEmpty()) return Snapshot(emptyList(), summary)
        val lines = ArrayList<String>()
        lines += "===== " + app.name + " ====="
        lines += appLines
        lines += ""
        lines += "===== " + crash.name + " ====="
        lines += crashLines
        return Snapshot(lines, summary)
    }

    fun export(target: File): Boolean = runCatching {
        target.bufferedWriter().use { writer ->
            appendFile(writer, DesktopLogFiles.appLog())
            appendFile(writer, DesktopLogFiles.crashLog())
        }
        true
    }.getOrDefault(false)

    fun clear() {
        for (file in listOf(DesktopLogFiles.appLog(), DesktopLogFiles.crashLog())) {
            if (file.isFile) runCatching { file.writeText("") }
            runCatching { File(file.parentFile, file.name + ".1").delete() }
        }
    }

    private fun appendFile(writer: Writer, file: File) {
        writer.write("===== " + file.name + " =====\n")
        if (file.isFile) file.forEachLine { line -> writer.write(line + "\n") }
        writer.write("\n")
    }

    private fun File.summaryText(): String = name + " " + sizeText(length())

    private fun sizeText(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> (bytes / 1024L).toString() + " KB"
        else -> bytes.toString() + " B"
    }

    private fun File.tailLines(max: Int): List<String> {
        if (!isFile) return emptyList()
        val lines = runCatching { readLines() }.getOrElse { return emptyList() }
        return if (lines.size <= max) lines else lines.subList(lines.size - max, lines.size)
    }

    internal class Snapshot(val lines: List<String>, val summary: String)
}
