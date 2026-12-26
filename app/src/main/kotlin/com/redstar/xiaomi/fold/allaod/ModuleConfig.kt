package com.redstar.xiaomi.fold.allaod

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log

/**
 * Shared state between the module UI and the hooked SystemUI process.
 *
 * State travels through [ModuleContentProvider] with separate write permissions
 * because the platform Settings provider rejects the calling identity from SystemUI.
 */
object ModuleConfig {
    /** Both the standalone UI and RedSTAR use this same host refresh path. */
    const val ACTION_REFRESH = "com.redstar.xiaomi.fold.allaod.ACTION_REFRESH"
    const val REFRESH_PERMISSION = "com.redstar.xiaomi.fold.allaod.permission.REFRESH"
    const val AOD_SETTINGS = "com.miui.aod"

    private val providerUri = Uri.parse("content://${ModuleContentProvider.AUTHORITY}")

    private fun call(context: Context, method: String, value: Int? = null): Int? =
        runCatching {
            val extras = Bundle().apply { value?.let { putInt("value", it) } }
            context.contentResolver.call(providerUri, method, null, extras)?.getInt("value", -1)
                ?.takeIf { it in 0..1 }
        }.getOrNull()

    fun readEnabled(context: Context): Boolean? = call(context, "get_enabled")?.let { it == 1 }

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        val value = if (enabled) 1 else 0
        if (call(context, "set_enabled", value) != value) return false
        for (host in Scope.entries) {
            // A missing host should not turn a successful preference write into an error.
            try {
                val intent = Intent(ACTION_REFRESH).setPackage(host.packageName)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY)
                context.sendBroadcast(intent)
            } catch (error: SecurityException) {
                Log.w("InnerFullAOD", "Could not notify $host", error)
            }
        }
        return true
    }

    fun isHookActive(context: Context): Boolean = (call(context, "get_hook_active") ?: 0) == 1

    fun markHookActive(context: Context) {
        call(context, "set_hook_active")
    }
}
