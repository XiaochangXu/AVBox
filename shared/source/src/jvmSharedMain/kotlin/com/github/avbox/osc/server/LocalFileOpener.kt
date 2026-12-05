package com.github.avbox.osc.server

import java.io.InputStream

object LocalFileOpener {

    @Volatile
    var provider: ((String) -> InputStream?)? = null

    fun open(path: String): InputStream? = provider?.invoke(path)
}
