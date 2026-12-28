package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.AbsXml

interface DetailEnricher {

    suspend fun checkPush(data: AbsXml): AbsXml

    fun checkThunder(data: AbsXml, index: Int)
}
