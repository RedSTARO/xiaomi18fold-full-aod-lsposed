package com.redstar.xiaomi.fold.allaod

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.redstar.settings.Launcher
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exercise the installed providers as the module itself without changing preferences. */
class SettingsContractTest {
    private val app: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val managerUri = Uri.parse("content://${app.packageName}.redstar.settings")

    @Test fun managerSharesTheCurrentSwitchAndOnlyOffersSafeOptions() {
        val reply = app.contentResolver.call(managerUri, "read", null, null)
        val page = JSONObject(requireNotNull(reply?.getString("page")))
        assertEquals(1, page.getInt("api"))
        val rows = page.getJSONArray("rows")
        val byKey = (0 until rows.length()).map { rows.getJSONObject(it) }.associateBy { it.getString("key") }
        assertEquals(setOf("enabled", "redstar.theme", "redstar.launcher"), byKey.keys)
        assertEquals(ModuleConfig.readEnabled(app).toString(), byKey.getValue("enabled").getString("value"))
        assertEquals(Launcher.visible(app).toString(), byKey.getValue("redstar.launcher").getString("value"))
        val oldValue = ModuleConfig.readEnabled(app)
        val invalid = Bundle().apply { putString("value", "not a boolean") }
        assertTrue(runCatching { app.contentResolver.call(managerUri, "write", "enabled", invalid) }.isFailure)
        assertEquals(oldValue, ModuleConfig.readEnabled(app))
    }

    @Test fun legacyBridgeRejectsInvalidFlagsAndModuleHookReports() {
        val uri = Uri.parse("content://${ModuleContentProvider.AUTHORITY}")
        val invalid = Bundle().apply { putInt("value", 2) }
        assertNull(app.contentResolver.call(uri, "set_enabled", null, invalid))
        val result = runCatching { app.contentResolver.call(uri, "set_hook_active", null, null) }
        assertTrue(result.exceptionOrNull() is SecurityException)
    }

    @Test fun independentSettingsActivityIsNotTheLauncherAlias() {
        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory("de.robv.android.xposed.category.MODULE_SETTINGS"),
            Intent("com.redstar.lsposed.action.MODULE_SETTINGS").addCategory(Intent.CATEGORY_DEFAULT),
        )
        for (intent in intents) {
            val activity = app.packageManager.queryIntentActivities(
                intent.setPackage(app.packageName), PackageManager.GET_META_DATA,
            ).single().activityInfo
            assertEquals("${app.packageName}.ui.MainActivity", activity.name)
            assertEquals(1, activity.metaData.getInt("com.redstar.lsposed.API"))
            assertEquals("内屏全屏息屏显示", activity.metaData.getString("com.redstar.lsposed.SUMMARY"))
        }
    }
}
