package com.redstar.xiaomi.fold.allaod

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process

/**
 * Small in-app key/value provider used to exchange state between the module UI and the
 * hooked SystemUI process. Settings.* is unreliable from SystemUI (the settings provider
 * rejects the calling identity), so this provider carries the flags. The two read
 * methods remain available even if a host cannot provide its own attribution.
 */
class ModuleContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        val prefs = context.getSharedPreferences(PREFS, 0)
        return when (method) {
            "get_enabled" -> Bundle().apply { putInt("value", prefs.getInt(KEY_ENABLED, 1)) }
            "set_enabled" -> {
                if (!BridgePolicy.canSetEnabled(Binder.getCallingUid(), Process.myUid())) {
                    throw SecurityException("Only the module can change settings")
                }
                val value = extras?.getInt("value", -1)?.takeIf { it in 0..1 } ?: return null
                prefs.edit().putInt(KEY_ENABLED, value).apply()
                Bundle().apply { putInt("value", value) }
            }
            "get_hook_active" -> Bundle().apply { putInt("value", prefs.getInt(KEY_HOOK_ACTIVE, 0)) }
            "set_hook_active" -> {
                // Android checks callingPackage against the Binder UID; also require the
                // installed SystemUI system app, not just a name or a shared UID.
                val systemUiUid = try {
                    context.packageManager.getApplicationInfo(BridgePolicy.SYSTEM_UI, 0)
                        .takeIf { it.flags and ApplicationInfo.FLAG_SYSTEM != 0 }?.uid
                } catch (_: PackageManager.NameNotFoundException) {
                    null
                }
                if (!BridgePolicy.canReportHook(Binder.getCallingUid(), callingPackage, systemUiUid)) {
                    throw SecurityException("Only SystemUI can report injection")
                }
                prefs.edit().putInt(KEY_HOOK_ACTIVE, 1).apply()
                Bundle().apply { putInt("value", 1) }
            }
            else -> null
        }
    }

    companion object {
        const val AUTHORITY = "com.redstar.xiaomi.fold.allaod.provider"
        const val PREFS = "module_config"
        const val KEY_ENABLED = "enabled"
        const val KEY_HOOK_ACTIVE = "hook_active"
    }
}
