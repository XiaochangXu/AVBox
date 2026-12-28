package com.github.avbox.osc.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailPlaybackModeControllerTest {

    private class Harness(
        var state: DetailPageState = DetailPageState.Ready,
        var preference: DetailPlayEntryMode = DetailPlayEntryMode.Fullscreen,
    ) {
        val scope = TestScope()
        val toasts = ArrayList<String>()
        var cancelCount = 0
        val controller = DetailPlaybackModeController(
            scope = scope,
            pageState = { state },
            loadingText = { "loading" },
            emptyText = { "empty" },
            noPlayableText = { "no-playable" },
            entryPreference = { preference },
            toast = { toasts.add(it) },
            cancelPendingParse = { cancelCount += 1 },
        )
    }

    private val landscape = DetailPlaybackFacts(landscape = true)
    private val portrait = DetailPlaybackFacts(landscape = false)

    @Test
    fun playWithoutContentOnlyNotifies() {
        val h = Harness()
        h.controller.onPlayRequested(DetailPlaybackEntry.PlayCapsule) { false }
        assertEquals(listOf("no-playable"), h.toasts)
        assertEquals(0, h.controller.playSignal.value)
        assertEquals(DetailPlayMode.Detail, h.controller.playMode.value)
    }

    @Test
    fun playUsesEntryPolicyAndSignalsOnce() {
        val h = Harness(preference = DetailPlayEntryMode.Fullscreen)
        h.controller.onPlayRequested(DetailPlaybackEntry.Episode) { true }
        assertEquals(1, h.controller.playSignal.value)
        assertEquals(DetailPlayMode.Fullscreen, h.controller.playMode.value)
        assertEquals(DetailPlayMode.Detail, h.controller.fullscreenOrigin.value)
        assertTrue(h.controller.enteringFullscreen.value)
        assertFalse(h.controller.fullScreen.value)

        h.controller.applyPlaybackEntry(DetailPlaybackEntry.Line)
        assertEquals(1, h.controller.playSignal.value)
    }

    @Test
    fun inlinePreferenceDoesNotRunFullscreenSlide() {
        val h = Harness(preference = DetailPlayEntryMode.Inline)
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        assertEquals(DetailPlayMode.Inline, h.controller.playMode.value)
        assertEquals(1, h.controller.playSignal.value)
        assertFalse(h.controller.enteringFullscreen.value)
        assertFalse(h.controller.fullScreen.value)
    }

    @Test
    fun gateRefusalChangesNothingButToast() {
        val h = Harness(state = DetailPageState.Loading)
        val mode = h.controller.onFullScreenToggleRequested(true, landscape)
        assertEquals(DetailPlayMode.Detail, mode)
        assertEquals(listOf("loading"), h.toasts)
        assertFalse(h.controller.enteringFullscreen.value)
        assertEquals(0, h.cancelCount)
    }

    @Test
    fun inlineExitSkipsSlideButCancelsPendingParse() {
        val h = Harness(preference = DetailPlayEntryMode.Inline)
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        h.controller.onFullScreenToggleRequested(true, landscape)
        assertEquals(DetailPlayMode.Inline, h.controller.fullscreenOrigin.value)
        h.controller.markRotationPending(false)

        h.controller.onFullScreenToggleRequested(false, landscape)

        assertEquals(DetailPlayMode.Inline, h.controller.playMode.value)
        assertFalse(h.controller.fullScreen.value)
        assertFalse(h.controller.enteringFullscreen.value)
        assertFalse(h.controller.exitingFullscreen.value)
        assertTrue(h.controller.rotating.value)
        assertEquals(1, h.cancelCount)
    }

    @Test
    fun fullscreenExitUsesSlideAndRotationFromOrientation() {
        val h = Harness()
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        h.controller.onEntrySlideFinished()
        assertEquals(DetailPlayMode.Fullscreen, h.controller.playMode.value)
        assertTrue(h.controller.fullScreen.value)

        val mode = h.controller.onFullScreenToggleRequested(false, portrait)

        assertEquals(DetailPlayMode.Detail, mode)
        assertFalse(h.controller.fullScreen.value)
        assertTrue(h.controller.exitingFullscreen.value)
        assertFalse(h.controller.rotating.value)
        assertEquals(1, h.cancelCount)

        h.controller.onExitSlideFinished()
        assertFalse(h.controller.exitingFullscreen.value)
        assertEquals(DetailPlayMode.Detail, h.controller.playMode.value)
    }

    @Test
    fun cancelEntryReturnsToOriginAndMarksExit() {
        val h = Harness()
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        h.controller.cancelEntrySlide()
        assertTrue(h.controller.exitingFullscreen.value)
        assertFalse(h.controller.enteringFullscreen.value)
        assertEquals(DetailPlayMode.Detail, h.controller.playMode.value)

        h.controller.cancelEntrySlide()
        assertTrue(h.controller.exitingFullscreen.value)
    }

    @Test
    fun rotatingInlineEntryFallsBackOnceAfterDelay() {
        val h = Harness(preference = DetailPlayEntryMode.Inline)
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        h.controller.onFullScreenToggleRequested(true, landscape)
        h.controller.markRotationPending(true)
        h.controller.onEntrySlideFinished()
        h.controller.onEntrySlideFinished()

        h.scope.advanceTimeBy(1199)
        h.scope.runCurrent()
        assertTrue(h.controller.enteringFullscreen.value)
        assertTrue(h.controller.rotating.value)

        h.scope.advanceTimeBy(1)
        h.scope.runCurrent()
        assertFalse(h.controller.enteringFullscreen.value)
        assertFalse(h.controller.rotating.value)
        assertTrue(h.controller.fullScreen.value)
        assertEquals(DetailPlayMode.Fullscreen, h.controller.playMode.value)
    }

    @Test
    fun resetClearsAllVisibleModes() {
        val h = Harness()
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        h.controller.markRotationPending(true)
        h.controller.reset()
        assertFalse(h.controller.fullScreen.value)
        assertFalse(h.controller.enteringFullscreen.value)
        assertFalse(h.controller.exitingFullscreen.value)
        assertFalse(h.controller.rotating.value)
        assertEquals(DetailPlayMode.Detail, h.controller.playMode.value)
        assertEquals(DetailPlayMode.Detail, h.controller.fullscreenOrigin.value)
    }

    @Test
    fun collapseOnlyLeavesInline() {
        val h = Harness()
        assertFalse(h.controller.collapseInline())
        h.preference = DetailPlayEntryMode.Inline
        h.controller.applyPlaybackEntry(DetailPlaybackEntry.PlayCapsule)
        assertTrue(h.controller.collapseInline())
        assertEquals(DetailPlayMode.Detail, h.controller.playMode.value)
        assertEquals(DetailPlayMode.Detail, h.controller.fullscreenOrigin.value)
    }
}
