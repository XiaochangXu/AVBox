package com.github.avbox.shared.core

import android.os.Trace

internal actual fun beginTraceSection(section: String) {
    Trace.beginSection(section)
}

internal actual fun endTraceSection() {
    Trace.endSection()
}
