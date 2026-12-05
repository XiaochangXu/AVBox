package com.github.avbox.osc.ui.platform

import com.github.avbox.osc.bean.ParseBean

object ParseListSource {

    var provider: () -> List<ParseBean> = { emptyList() }
}
