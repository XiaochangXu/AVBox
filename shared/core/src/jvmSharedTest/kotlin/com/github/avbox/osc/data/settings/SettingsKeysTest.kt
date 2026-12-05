package com.github.avbox.osc.data.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsKeysTest {

    @Test
    fun allSettingsKeysStayAtFrozenCount() {
        assertEquals(67, SettingsKeys.ALL.size)
    }

    @Test
    fun allSettingsKeysAreUnique() {
        assertEquals(SettingsKeys.ALL.size, SettingsKeys.ALL.toSet().size)
    }
}
