package com.github.avbox.osc.ui.platform

import com.github.avbox.osc.bean.DanmuSearchResult

object DanmuSource {

    var search: suspend (word: String, episode: String) -> Result<List<DanmuSearchResult>> =
        { _, _ -> Result.success(emptyList()) }

    var load: suspend (item: DanmuSearchResult) -> Result<String> = { Result.success("") }

    var cancel: () -> Unit = {}
}
