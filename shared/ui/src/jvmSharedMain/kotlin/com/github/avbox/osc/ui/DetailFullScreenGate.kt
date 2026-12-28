package com.github.avbox.osc.ui

object DetailFullScreenGate {

    fun refusalReason(
        state: DetailPageState,
        loadingText: () -> String,
        emptyText: () -> String,
    ): String? = when (state) {
        is DetailPageState.Empty -> state.msg?.takeIf { it.isNotBlank() } ?: emptyText()
        DetailPageState.Ready -> null
        DetailPageState.Loading -> loadingText()
    }
}
