package com.github.avbox.osc.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal class DetailPlaybackModeController(
    private val scope: CoroutineScope,
    private val pageState: () -> DetailPageState,
    private val loadingText: () -> String,
    private val emptyText: () -> String,
    private val noPlayableText: () -> String,
    private val entryPreference: () -> DetailPlayEntryMode,
    private val toast: (String) -> Unit,
    private val cancelPendingParse: () -> Unit,
) {

    private val _fullScreen = MutableStateFlow(false)
    val fullScreen = _fullScreen.asStateFlow()
    private val _playMode = MutableStateFlow(DetailPlayMode.Detail)
    val playMode = _playMode.asStateFlow()
    private val _fullscreenOrigin = MutableStateFlow(DetailPlayMode.Detail)
    val fullscreenOrigin = _fullscreenOrigin.asStateFlow()
    private val _rotating = MutableStateFlow(false)
    val rotating = _rotating.asStateFlow()
    private val _enteringFullscreen = MutableStateFlow(false)
    val enteringFullscreen = _enteringFullscreen.asStateFlow()
    private val _exitingFullscreen = MutableStateFlow(false)
    val exitingFullscreen = _exitingFullscreen.asStateFlow()
    private val _playSignal = MutableStateFlow(0)
    val playSignal = _playSignal.asStateFlow()

    private var entryRotationFallback: Job? = null

    fun onPlayRequested(entry: DetailPlaybackEntry, playable: () -> Boolean) {
        if (!playable()) {
            toast(noPlayableText())
            return
        }
        applyPlaybackEntry(entry)
    }

    fun applyPlaybackEntry(entry: DetailPlaybackEntry, resumable: Boolean = false) {
        val plan = DetailPlaybackPolicy.plan(entry, entryPreference(), resumable)
        val current = _playMode.value
        when {
            plan.targetMode == DetailPlayMode.Fullscreen && current == DetailPlayMode.Detail -> enterFullscreen()
            plan.targetMode == DetailPlayMode.Inline && current == DetailPlayMode.Detail -> _playMode.value = DetailPlayMode.Inline
        }
        if (plan.startPlayback) _playSignal.value += 1
    }

    fun onFullScreenToggleRequested(requested: Boolean, facts: DetailPlaybackFacts): DetailPlayMode {
        if (requested) {
            val reason = DetailFullScreenGate.refusalReason(
                pageState(),
                loadingText = loadingText,
                emptyText = emptyText,
            )
            if (reason != null) {
                toast(reason)
                return _playMode.value
            }
            enterFullscreen()
            return _playMode.value
        }
        if (_fullscreenOrigin.value == DetailPlayMode.Inline) {
            _fullScreen.value = false
            _enteringFullscreen.value = false
            _exitingFullscreen.value = false
            _rotating.value = DetailPlaybackCommands.exitFullScreenState(facts).second
            cancelPendingParse()
            _playMode.value = DetailPlayMode.Inline
            return _playMode.value
        }
        val next = DetailFullScreenSlide.exit(slideState()) ?: return _playMode.value
        applySlideState(next)
        cancelPendingParse()
        _rotating.value = DetailPlaybackCommands.exitFullScreenState(facts).second
        _playMode.value = DetailPlayMode.Detail
        return _playMode.value
    }

    fun collapseInline(): Boolean {
        if (_playMode.value != DetailPlayMode.Inline) return false
        _playMode.value = DetailPlayMode.Detail
        _fullscreenOrigin.value = DetailPlayMode.Detail
        _rotating.value = false
        return true
    }

    fun reset() {
        _playMode.value = DetailPlayMode.Detail
        _fullscreenOrigin.value = DetailPlayMode.Detail
        _fullScreen.value = false
        _enteringFullscreen.value = false
        _exitingFullscreen.value = false
        _rotating.value = false
    }

    fun settleRotation() {
        if (!_rotating.value) return
        _rotating.value = false
    }

    fun onEntrySlideFinished() {
        if (_rotating.value && _fullscreenOrigin.value == DetailPlayMode.Inline) {
            if (entryRotationFallback?.isActive == true) return
            entryRotationFallback = scope.launch {
                delay(1200)
                if (_enteringFullscreen.value && _rotating.value) {
                    _rotating.value = false
                    val next = DetailFullScreenSlide.entryFinished(slideState()) ?: return@launch
                    applySlideState(next)
                }
            }
            return
        }
        val next = DetailFullScreenSlide.entryFinished(slideState()) ?: return
        applySlideState(next)
    }

    fun markRotationPending(pending: Boolean) {
        _rotating.value = pending
    }

    fun onExitSlideFinished() {
        applySlideState(DetailFullScreenSlide.exitFinished(slideState()))
    }

    fun cancelEntrySlide() {
        val next = DetailFullScreenSlide.cancelEntry(slideState()) ?: return
        applySlideState(next)
        _playMode.value = _fullscreenOrigin.value
    }

    private fun enterFullscreen() {
        if (_playMode.value == DetailPlayMode.Fullscreen) return
        _fullscreenOrigin.value = _playMode.value
        val next = DetailFullScreenSlide.enter(slideState())
        if (next != null) applySlideState(next)
        _playMode.value = DetailPlayMode.Fullscreen
    }

    private fun slideState() = DetailFullScreenSlideState(
        fullScreen = _fullScreen.value,
        entering = _enteringFullscreen.value,
        exiting = _exitingFullscreen.value,
    )

    private fun applySlideState(state: DetailFullScreenSlideState) {
        _fullScreen.value = state.fullScreen
        _enteringFullscreen.value = state.entering
        _exitingFullscreen.value = state.exiting
    }
}
