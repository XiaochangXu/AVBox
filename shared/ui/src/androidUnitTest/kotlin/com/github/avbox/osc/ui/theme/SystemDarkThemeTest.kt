package com.github.avbox.osc.ui.theme

import android.content.res.Configuration
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemDarkThemeTest {

    @Test
    fun nightModeYesIsDark() {
        assertTrue(isNightUiMode(Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL))
    }

    @Test
    fun nightModeNoIsLight() {
        assertFalse(isNightUiMode(Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_NORMAL))
    }

    @Test
    fun nightModeUndefinedIsLight() {
        assertFalse(isNightUiMode(Configuration.UI_MODE_NIGHT_UNDEFINED or Configuration.UI_MODE_TYPE_NORMAL))
    }

    @Test
    fun nightMaskIgnoresUiModeType() {
        assertTrue(isNightUiMode(Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_TELEVISION))
        assertFalse(isNightUiMode(Configuration.UI_MODE_NIGHT_NO or Configuration.UI_MODE_TYPE_CAR))
    }
}
