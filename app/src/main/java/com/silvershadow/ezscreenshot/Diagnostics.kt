package com.silvershadow.ezscreenshot

import android.content.Context

/** Legacy call sites are inert: no diagnostic UI, writer, phone-log reader or background job.
 * Old local log files are left untouched rather than deleting owner data during an upgrade. */
@Suppress("UNUSED_PARAMETER")
internal object Diagnostics {
    fun isOn(context: Context) = false
    fun log(context: Context, event: String) = Unit
    fun logScreen(context: Context, inspection: String) = Unit
    fun keepPhoneLog(context: Context, helper: ICaptureService) = Unit
    fun versionOf(context: Context, packageName: String): String = runCatching {
        context.packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    }.getOrDefault("")
}
