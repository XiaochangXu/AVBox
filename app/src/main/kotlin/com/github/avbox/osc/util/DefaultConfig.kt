package com.github.avbox.osc.util

import android.content.Context
import android.content.pm.PackageManager

object DefaultConfig {

    @JvmStatic
    fun appVersionCode(hostContext: Context): Int {
        val pm = hostContext.packageManager
        try {
            val packageInfo = pm.getPackageInfo(hostContext.packageName, 0)
            return packageInfo.versionCode
        } catch (e: PackageManager.NameNotFoundException) {
            AppLog.e("DefaultConfig", e)
        }
        return -1
    }

    @JvmStatic
    fun appVersionName(hostContext: Context): String? {
        val pm = hostContext.packageManager
        try {
            val packageInfo = pm.getPackageInfo(hostContext.packageName, 0)
            return packageInfo.versionName
        } catch (e: PackageManager.NameNotFoundException) {
            AppLog.e("DefaultConfig", e)
        }
        return ""
    }
}
