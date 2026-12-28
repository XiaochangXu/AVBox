package com.github.avbox.desktop

import com.github.avbox.shared.ui.resources.Res
import com.github.avbox.shared.ui.resources.cast_hint
import com.github.avbox.shared.ui.resources.toast_config_fetch_failed
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResourceStringsTest {

    @Test
    fun convertsEscapedNewlines() = runBlocking {
        val text = getString(Res.string.cast_hint)
        assertTrue(text, text.contains("\n"))
        assertFalse(text, text.contains("\\n"))
    }

    @Test
    fun substitutesPositionalArguments() = runBlocking {
        val text = getString(Res.string.toast_config_fetch_failed, "boom")
        assertTrue(text, text.contains("boom"))
        assertFalse(text, text.contains("%1"))
    }
}
