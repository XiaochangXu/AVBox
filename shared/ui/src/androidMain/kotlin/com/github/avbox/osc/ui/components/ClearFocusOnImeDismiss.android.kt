package com.github.avbox.osc.ui.components

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusManager

private const val ImeFocusGraceMs = 400L

@OptIn(ExperimentalLayoutApi::class)
@Composable
actual fun ClearFocusOnImeDismiss(
    focusManager: FocusManager,
    fieldFocused: Boolean,
) {
    val imeVisible = WindowInsets.isImeVisible
    var imeWasVisible by remember { mutableStateOf(false) }
    var focusedSince by remember { mutableStateOf(0L) }
    LaunchedEffect(fieldFocused) {
        if (fieldFocused) focusedSince = System.nanoTime() / 1_000_000
    }
    LaunchedEffect(imeVisible) {
        val justFocused = System.nanoTime() / 1_000_000 - focusedSince < ImeFocusGraceMs
        if (imeWasVisible && !imeVisible && fieldFocused && !justFocused) {
            focusManager.clearFocus()
        }
        imeWasVisible = imeVisible
    }
}
