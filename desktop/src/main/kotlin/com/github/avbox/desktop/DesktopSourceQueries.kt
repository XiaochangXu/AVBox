package com.github.avbox.desktop

import com.github.avbox.osc.sourcedata.SourceQueries
import com.github.avbox.osc.sourcedata.SourceQueriesImpl
import kotlinx.coroutines.Dispatchers

class DesktopSourceQueries(
    internal val impl: SourceQueriesImpl = SourceQueriesImpl(dispatcher = { Dispatchers.Default }),
) : SourceQueries by impl
