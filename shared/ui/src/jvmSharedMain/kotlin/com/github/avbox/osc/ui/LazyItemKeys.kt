package com.github.avbox.osc.ui

fun <T> List<T>.uniqueLazyKeys(keyOf: (T) -> String): List<String> {
    val used = HashSet<String>(size)
    return map { item ->
        val base = keyOf(item)
        var candidate = base
        var n = 0
        while (!used.add(candidate)) {
            n++
            candidate = base + "#" + n
        }
        candidate
    }
}
