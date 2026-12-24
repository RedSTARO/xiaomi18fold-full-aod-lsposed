package com.redstar.xiaomi.fold.allaod

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Small in-app key/value provider used to exchange state between the module UI and the
 * hooked SystemUI process. Settings.* is unreliable from SystemUI (the settings provider
 * rejects the calling identity), so this provider (no caller checks) carries the flags.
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
                val value = extras?.getInt("value") ?: 1
                prefs.edit().putInt(KEY_ENABLED, value).apply()
                Bundle().apply { putInt("value", value) }
            }
            "get_hook_active" -> Bundle().apply { putInt("value", prefs.getInt(KEY_HOOK_ACTIVE, 0)) }
            "set_hook_active" -> {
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
