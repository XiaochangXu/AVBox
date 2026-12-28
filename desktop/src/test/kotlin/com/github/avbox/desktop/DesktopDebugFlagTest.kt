package com.github.avbox.desktop

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopDebugFlagTest {

    @After
    fun clearProperty() {
        System.clearProperty(DEBUG_PROPERTY)
        System.clearProperty(TRACE_PROPERTY)
    }

    @Test
    fun debugDefaultsToFalseWithoutProperty() {
        System.clearProperty(DEBUG_PROPERTY)
        assertFalse(desktopDebugEnabled)
    }

    @Test
    fun debugTurnsOffWhenPropertyIsFalse() {
        System.setProperty(DEBUG_PROPERTY, "false")
        assertFalse(desktopDebugEnabled)
    }

    @Test
    fun debugTurnsOnWhenPropertyIsTrue() {
        System.setProperty(DEBUG_PROPERTY, "true")
        assertTrue(desktopDebugEnabled)
    }

    @Test
    fun debugFallsBackToFalseOnUnparsableValue() {
        System.setProperty(DEBUG_PROPERTY, "yes")
        assertFalse(desktopDebugEnabled)
        System.setProperty(DEBUG_PROPERTY, "")
        assertFalse(desktopDebugEnabled)
    }

    @Test
    fun traceDefaultsToFalseWithoutProperty() {
        System.clearProperty(TRACE_PROPERTY)
        assertFalse(desktopTraceEnabled)
    }

    @Test
    fun traceTurnsOnWhenPropertyIsTrue() {
        System.setProperty(TRACE_PROPERTY, "true")
        assertTrue(desktopTraceEnabled)
    }

    private companion object {
        const val DEBUG_PROPERTY = "avbox.desktop.debug"
        const val TRACE_PROPERTY = "avbox.desktop.trace"
    }
}
