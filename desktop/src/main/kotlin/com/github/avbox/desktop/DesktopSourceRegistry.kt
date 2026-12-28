package com.github.avbox.desktop

import com.github.avbox.osc.bean.SourceBean
import com.github.avbox.osc.sourcedata.RemoteSourceGateway
import com.github.avbox.osc.sourcedata.SourceRegistry
import com.github.avbox.osc.sourcedata.SpiderHost

class DesktopSourceRegistry(
    private val spiders: (SourceBean) -> SpiderHost?,
    private val config: () -> DesktopConfig = { DesktopConfigStore.current() },
) : SourceRegistry {

    override fun source(key: String?): SourceBean? = config().source(key)

    override fun sourceBeans(): List<SourceBean> = config().sources

    override fun homeSourceBean(): SourceBean? = config().homeSourceBean()

    override fun spider(bean: SourceBean): SpiderHost? = spiders(bean)

    override fun vipParseFlags(): List<String> = config().flags

    override fun remoteGateway(): RemoteSourceGateway? = null
}
