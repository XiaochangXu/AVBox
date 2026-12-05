package com.github.avbox.desktop.python

import java.io.Closeable

interface PyProcess : Closeable {

    fun isAlive(): Boolean

    fun writeLine(line: String)

    fun readLine(): String?
}

class PyTimeoutException(message: String) : Exception(message)

class PyProcessDeadException(message: String) : Exception(message)
