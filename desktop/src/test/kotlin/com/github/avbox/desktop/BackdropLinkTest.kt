package com.github.avbox.desktop

import com.kyant.backdrop.RuntimeShader
import com.kyant.backdrop.asComposeShader
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported

import org.junit.Assert.assertTrue
import org.junit.Test

class BackdropLinkTest {

    @Test
    fun linksBackdropOnDesktopJvm() {
        assertTrue(isRenderEffectSupported())
        assertTrue(isRuntimeShaderSupported())
    }

    @Test
    fun buildsRuntimeShaderOnSkia() {
        val shader = RuntimeShader("half4 main(float2 coord) { return half4(1.0); }")
        shader.asComposeShader()
    }
}
