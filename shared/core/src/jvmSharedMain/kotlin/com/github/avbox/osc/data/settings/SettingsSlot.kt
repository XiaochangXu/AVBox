package com.github.avbox.osc.data.settings

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class SettingsSlot<T>(initial: T) {

    private val writeLock = Any()

    private val _state = MutableStateFlow(initial)

    val state: StateFlow<T> = _state.asStateFlow()

    val current: T
        get() = _state.value

    fun set(persist: (T) -> Unit, transform: (T) -> T) {
        synchronized(writeLock) {
            val next = transform(_state.value)
            persist(next)
            _state.value = next
        }
    }

    fun reload(load: () -> T) {
        synchronized(writeLock) {
            _state.value = load()
        }
    }
}
