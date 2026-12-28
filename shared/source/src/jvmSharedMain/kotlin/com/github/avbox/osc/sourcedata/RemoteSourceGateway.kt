package com.github.avbox.osc.sourcedata

interface RemoteSourceGateway {

    suspend fun post(api: String?, params: Map<String, String>?, header: Map<String, String>?): String?
}
