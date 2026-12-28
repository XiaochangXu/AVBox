package com.github.avbox.osc.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.FocusManager

@Composable
expect fun ClearFocusOnImeDismiss(
    focusManager: FocusManager,
    fieldFocused: Boolean,
)
