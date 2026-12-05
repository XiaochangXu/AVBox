package com.github.avbox.osc.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LazyItemKeysTest {

    @Test
    fun keepsUniqueKeysUnchanged() {
        assertEquals(listOf("a", "b"), listOf("a", "b").uniqueLazyKeys { it })
    }

    @Test
    fun suffixesRepeatedKeys() {
        assertEquals(listOf("a", "a#1", "a#2", "b"), listOf("a", "a", "a", "b").uniqueLazyKeys { it })
    }

    @Test
    fun keepsBlankKeysDistinct() {
        assertEquals(listOf("", "#1", "#2"), listOf("", "", "").uniqueLazyKeys { it })
    }

    @Test
    fun suffixedKeyDoesNotCollide() {
        assertEquals(listOf("a", "a#1", "a#1#1"), listOf("a", "a", "a#1").uniqueLazyKeys { it })
    }
}
