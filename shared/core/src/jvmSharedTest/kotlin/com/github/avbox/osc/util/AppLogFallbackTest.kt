package com.github.avbox.osc.util

import com.github.avbox.shared.core.PlatformEnv

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test

import java.io.ByteArrayOutputStream
import java.io.PrintStream

class AppLogFallbackTest {

    @Test
    fun writesToStderrWhenPlatformEnvMissing() {
        assumeFalse(PlatformEnv.isInstalled())
        val original = System.err
        val buffer = ByteArrayOutputStream()
        System.setErr(PrintStream(buffer, true, "UTF-8"))
        try {
            AppLog.e("echo-kv fallback-probe")
        } finally {
            System.setErr(original)
        }
        assertTrue(buffer.toString("UTF-8").contains("fallback-probe"))
    }
}
