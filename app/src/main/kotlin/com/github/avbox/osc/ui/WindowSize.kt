package com.github.avbox.osc.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

@Composable
fun currentWindowWidthClass(): WindowWidthClass =
    WindowSize.classify(LocalConfiguration.current.screenWidthDp)
