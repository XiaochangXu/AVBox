package com.github.avbox.osc.api

import android.net.Uri
import android.os.Environment

import com.github.avbox.osc.io.LocalSourceTree
import com.github.avbox.osc.util.AppContextHolder
import com.github.avbox.osc.util.PermissionHelper

import java.io.File

internal object LocalConfigSource {

    fun isRemote(apiUrl: String?): Boolean {
        return apiUrl != null && (apiUrl.startsWith("http://") || apiUrl.startsWith("https://"))
    }

    fun isUnreadable(apiUrl: String): Boolean {
        val path = path(apiUrl) ?: return false
        val app = requireNotNull(AppContextHolder.context()) { "app instance not ready" }
        if (LocalSourceTree.serves(app, path)) return false
        return !PermissionHelper.isStorageGranted(app) && !File(path).canRead()
    }

    fun isMissing(apiUrl: String): Boolean {
        val path = path(apiUrl) ?: return false
        val app = requireNotNull(AppContextHolder.context()) { "app instance not ready" }
        if (LocalSourceTree.serves(app, path)) return false
        return !File(path).exists()
    }

    private fun path(apiUrl: String?): String? {
        if (apiUrl == null) return null
        var url = apiUrl
        val pk = url.indexOf(";pk;")
        if (pk >= 0) url = url.substring(0, pk)
        val query = url.indexOf('?')
        if (query >= 0) url = url.substring(0, query)
        if (url.startsWith("clan://localhost/")) {
            return Environment.getExternalStorageDirectory().getAbsolutePath() +
                    "/" + Uri.decode(url.substring("clan://localhost/".length))
        }
        if (url.startsWith("file://")) {
            return Uri.decode(url.substring("file://".length))
        }
        return null
    }
}
