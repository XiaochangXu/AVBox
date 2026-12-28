package com.github.avbox.osc.util

object VodKeys {

    fun of(sourceKey: String?, vodId: String?): String =
        sourceKey.orEmpty() + "|" + vodId.orEmpty()
}
