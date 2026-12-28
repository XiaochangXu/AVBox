package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.SourceBean
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class SourceRuntimeStateTimeoutTest {

    @After
    fun tearDown() {
        SourceRuntimeState.installTimeoutProvider(null)
    }

    @Test
    fun providerOverridesDefaultTimeout() {
        val bean = SourceBean().apply {
            key = "demo"
            timeout = 15
        }
        assertEquals(15, SourceRuntimeState.timeoutSeconds(bean))
        SourceRuntimeState.installTimeoutProvider { 60 }
        assertEquals(60, SourceRuntimeState.timeoutSeconds(bean))
    }

    @Test
    fun providerCanFallBackPerSource() {
        val bean = SourceBean().apply {
            key = "demo"
            timeout = 20
        }
        SourceRuntimeState.installTimeoutProvider { if (it.key == "demo") 60 else null }
        assertEquals(60, SourceRuntimeState.timeoutSeconds(bean))
        assertEquals(20, SourceRuntimeState.timeoutSeconds(SourceBean().apply { key = "other"; timeout = 20 }))
    }
}
