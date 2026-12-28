package com.github.avbox.osc.sourcedata

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Dispatchers

class SourceViewModel(
    internal val impl: SourceQueriesImpl = SourceQueriesImpl(
        detailEnricher = { gson, detail -> PushDetailResolver(gson, detail) },
        dispatcher = { Dispatchers.Main.immediate },
    ),
) : ViewModel(), SourceQueries by impl
