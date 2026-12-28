package com.github.avbox.osc.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleSourceClientTest {

    @Test
    fun keepsHintWithSupportedExtension() {
        assertEquals(
            "影片名.srt",
            SubtitleSourceClient.buildFileName("影片名.srt", null, "https://host/a.ass"),
        )
    }

    @Test
    fun reusesUrlExtensionWhenHintHasNone() {
        assertEquals(
            "影片名.ass",
            SubtitleSourceClient.buildFileName("影片名", null, "https://host/sub/a.ass?token=1"),
        )
    }

    @Test
    fun fallsBackToSrtWhenNoExtensionAnywhere() {
        assertEquals(
            "1.srt",
            SubtitleSourceClient.buildFileName(null, null, "https://host/download/1"),
        )
    }

    @Test
    fun sanitizesIllegalNameCharacters() {
        assertEquals(
            "a_b_.srt",
            SubtitleSourceClient.buildFileName("a:b?.srt", null, "https://host/a.srt"),
        )
    }

    @Test
    fun stripsPathFromHint() {
        assertEquals(
            "c.srt",
            SubtitleSourceClient.buildFileName("a/b/c.srt", null, "https://host/a.srt"),
        )
    }

    @Test
    fun decodesUrlEncodedHint() {
        assertEquals(
            "影.srt",
            SubtitleSourceClient.buildFileName("%E5%BD%B1.srt", null, "https://host/a.srt"),
        )
    }

    @Test
    fun recognizesSupportedExtensions() {
        assertTrue(SubtitleSourceClient.isSupportedSubtitleFile("a.SRT"))
        assertTrue(SubtitleSourceClient.isSupportedSubtitleFile("a.ass"))
        assertTrue(SubtitleSourceClient.isSupportedSubtitleFile("a.stl"))
        assertTrue(SubtitleSourceClient.isSupportedSubtitleFile("a.ttml"))
        assertFalse(SubtitleSourceClient.isSupportedSubtitleFile("a.vtt"))
        assertFalse(SubtitleSourceClient.isSupportedSubtitleFile("a.zip"))
        assertFalse(SubtitleSourceClient.isSupportedSubtitleFile(null))
    }

    @Test
    fun parsesPlainDispositionFileName() {
        assertEquals(
            "影片.ass",
            SubtitleSourceClient.fileNameFromDisposition("attachment; filename=\"影片.ass\""),
        )
    }

    @Test
    fun parsesEncodedDispositionFileName() {
        assertEquals(
            "影.srt",
            SubtitleSourceClient.fileNameFromDisposition("attachment; filename*=UTF-8''%E5%BD%B1.srt"),
        )
    }

    @Test
    fun ignoresInvalidDisposition() {
        assertEquals(null, SubtitleSourceClient.fileNameFromDisposition(null))
        assertEquals(null, SubtitleSourceClient.fileNameFromDisposition("attachment"))
    }

    @Test
    fun keepsIllegalPercentSequenceInsteadOfThrowing() {
        assertEquals(
            "100%.srt",
            SubtitleSourceClient.buildFileName("100%.srt", null, "https://host/a.srt"),
        )
    }

    @Test
    fun ignoresQueryStringWhenDerivingExtension() {
        assertEquals(
            "a.ass",
            SubtitleSourceClient.buildFileName(null, null, "https://host/sub/a.ass?token=1#x"),
        )
    }

    @Test
    fun detectsHtmlDownloadBody() {
        assertTrue(SubtitleSourceClient.looksLikeHtml("<!DOCTYPE html><html>".toByteArray()))
        assertTrue(SubtitleSourceClient.looksLikeHtml("  \n<html><body>login".toByteArray()))
        assertFalse(SubtitleSourceClient.looksLikeHtml("[Script Info]\nScriptType: v4.00+".toByteArray()))
        assertFalse(SubtitleSourceClient.looksLikeHtml(byteArrayOf()))
    }
}
