package com.github.avbox.osc.sourcedata

import com.github.avbox.osc.bean.SourceBean

interface SourceRegistry {

    fun source(key: String?): SourceBean?

    fun sourceBeans(): List<SourceBean>

    fun homeSourceBean(): SourceBean?

    fun spider(bean: SourceBean): SpiderHost?

    fun vipParseFlags(): List<String>

    fun remoteGateway(): RemoteSourceGateway?

    companion object {

        @Volatile
        private var factory: (() -> SourceRegistry)? = null

        fun install(provider: () -> SourceRegistry) {
            factory = provider
        }

        fun get(): SourceRegistry = factory?.invoke() ?: EmptySourceRegistry
    }
}

internal object EmptySourceRegistry : SourceRegistry {

    override fun source(key: String?): SourceBean? = null

    override fun sourceBeans(): List<SourceBean> = emptyList()

    override fun homeSourceBean(): SourceBean? = null

    override fun spider(bean: SourceBean): SpiderHost? = null

    override fun vipParseFlags(): List<String> = emptyList()

    override fun remoteGateway(): RemoteSourceGateway? = null
}
