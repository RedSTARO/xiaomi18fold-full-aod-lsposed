package com.redstar.xiaomi.fold.allaod.hook

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.util.Log
import com.redstar.xiaomi.fold.allaod.ModuleConfig
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Modern (libxposed API 102) module enabling inner-screen full AOD on foldables whose
 * device feature config ships `inner_screen_support_aod_fullscreen=false`.
 *
 * SystemUI gates full AOD per screen through
 * `DozeServiceHostInjector.isCurrentScreenFullAodEnabled()`:
 *   if (!mFullAodEnable) return false;
 *   if (isFoldLargeScreenAndNotPad(ctx) && !MiuiConfigs.INNER_SCREEN_SUPPORT_FULL_AOD) return false;
 *   return true;
 * Hooking that method and forcing `true` lets the inner screen run full AOD in both
 * "always-on" and "smart display" AOD modes.
 */
import android.os.SystemClock

class InnerFullAodModule : XposedModule() {

    private var hostContext: Context? = null
    private var lastRefreshAt = 0L

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        Log.i(TAG, "onModuleLoaded api=${getApiVersion()} fw=${getFrameworkName()}")
    }

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        Log.i(TAG, "onPackageLoaded pkg=${param.packageName} first=${param.isFirstPackage}")
        if (param.packageName != TARGET_PACKAGE) return

        try {
            val clazz = Class.forName(TARGET_CLASS, false, param.defaultClassLoader)
            val method = clazz.getMethod(TARGET_METHOD)
            Log.i(TAG, "resolved $clazz#$TARGET_METHOD")

            hook(method).intercept { chain ->
                refreshEnabledIfStale()
                if (enabled) true else chain.proceed()
            }
            Log.i(TAG, "hook installed enabled=$enabled")

            // Context resolution touches ActivityThread/PackageManager which re-enters
            // onPackageLoaded during classloader creation, so defer it to the main looper.
            val initial = hostContext()
            hostContext = initial
            if (initial != null) {
                Handler(initial.mainLooper).post { postSetup(hostContext() ?: initial) }
            } else {
                Log.w(TAG, "no host context")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "onPackageLoaded failed", t)
        }
    }

    private fun postSetup(context: Context) {
        runCatching { enabled = ModuleConfig.isEnabled(context) }
            .onFailure { Log.e(TAG, "isEnabled failed", it) }
        runCatching { ModuleConfig.markHookActive(context) }
            .onFailure { Log.e(TAG, "markHookActive failed", it) }
        Log.i(TAG, "settings applied enabled=$enabled")
        runCatching { registerRefreshReceiver(context) }
            .onFailure { Log.w(TAG, "refresh receiver unavailable, falling back to polling", it) }
    }

    /** Poll the enabled flag at most once per REFRESH_TTL_MS (receiver may be unavailable). */
    private fun refreshEnabledIfStale() {
        val now = SystemClock.uptimeMillis()
        if (now - lastRefreshAt < REFRESH_TTL_MS) return
        lastRefreshAt = now
        val context = hostContext() ?: hostContext ?: return
        runCatching { enabled = ModuleConfig.isEnabled(context) }
            .onFailure { Log.w(TAG, "poll failed", it) }
    }

    private fun registerRefreshReceiver(context: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                enabled = ModuleConfig.isEnabled(ctx)
                log(Log.INFO, TAG, "refreshed enabled=$enabled")
            }
        }
        val filter = IntentFilter(ACTION_REFRESH)
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
    }

    private fun hostContext(): Context? = runCatching {
        val activityThread = Class.forName("android.app.ActivityThread")
        // Prefer the application context (correct package attribution for AMS calls);
        // fall back to the system context, which is only used to reach the main looper.
        (activityThread.getMethod("currentApplication").invoke(null) as? Context)
            ?: activityThread.getMethod("currentActivityThread").invoke(null)?.let { thread ->
                thread.javaClass.getMethod("getSystemContext").invoke(thread) as? Context
            }
    }.getOrNull()

    companion object {
        const val TAG = "InnerFullAOD"
        const val TARGET_PACKAGE = "com.android.systemui"
        const val TARGET_CLASS = "com.android.keyguard.injector.DozeServiceHostInjector"
        const val TARGET_METHOD = "isCurrentScreenFullAodEnabled"
        const val ACTION_REFRESH = "com.redstar.xiaomi.fold.allaod.ACTION_REFRESH"
        const val REFRESH_TTL_MS = 3000L

        @Volatile
        private var enabled: Boolean = true
    }
}
