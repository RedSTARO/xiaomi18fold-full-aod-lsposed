package com.redstar.xiaomi.fold.allaod.hook

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.redstar.xiaomi.fold.allaod.BridgePolicy
import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.ModuleConfig
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface

/**
 * Modern (libxposed API 102) module enabling inner-screen full AOD on foldables whose
 * device feature config ships `inner_screen_support_aod_fullscreen=false`.
 *
 * Two independent gates read that device feature and both must be bypassed:
 *
 * 1. SystemUI: `com.android.keyguard.injector.DozeServiceHostInjector#isCurrentScreenFullAodEnabled()`
 *    (via `MiuiConfigs.INNER_SCREEN_SUPPORT_FULL_AOD`) gates the keyguard full-AOD pipeline.
 *
 * 2. MIUI AOD plugin (loaded in the SystemUI process): `com.miui.aod.Utils#isInnerScreenSupportFsAod()`
 *    reads the same feature in `<clinit>`, and `Utils#isCurrentScreenSupportFsAod(Context)`
 *    (`inLargeScreen && !isInnerScreenSupportFsAod -> false`) gates the actual AOD rendering:
 *    `DozeHost#prepareAodViewAndShow` sets the AOD container transition alpha to 0 on the inner
 *    screen and the doze machine then drives the panel to OFF instead of DOZE (black screen).
 *
 * Hooking all of them to return `true` lets the inner screen run full AOD in both
 * "always-on" and "smart display" AOD modes, same as the outer screen.
 */
class InnerFullAodModule : XposedModule() {

    private var hostContext: Context? = null
    private var lastRefreshAt = 0L
    private var pendingLoaders: List<ClassLoader> = emptyList()
    private var systemUiGate = false
    @Volatile private var awaitingDream = false
    private var settingsText = false
    @Volatile private var pluginHooks = 0
    private var cachedHint: String? = null

    override fun onModuleLoaded(param: XposedModuleInterface.ModuleLoadedParam) {
        Log.i(TAG, "onModuleLoaded api=${getApiVersion()} fw=${getFrameworkName()}")
    }

    override fun onPackageLoaded(param: XposedModuleInterface.PackageLoadedParam) {
        Log.i(TAG, "onPackageLoaded pkg=${param.packageName} first=${param.isFirstPackage}")
        when (param.packageName) {
            TARGET_PACKAGE -> {
                pendingLoaders = listOfNotNull(param.defaultClassLoader).distinct()
                systemUiGate = hookSystemUiGate()
                pluginHooks = hookPluginGates(pendingLoaders)
                awaitingDream = hookDozeServiceObserver()
            }
            SETTINGS_PACKAGE -> settingsText = hookSettingsText()
            else -> return
        }

        // Context resolution touches ActivityThread/PackageManager which re-enters
        // onPackageLoaded during classloader creation, so defer it to the main looper.
        val packageName = param.packageName
        Handler(Looper.getMainLooper()).post {
            val context = hostContext() ?: return@post
            hostContext = context
            postSetup(context, packageName)
        }
    }

    /**
     * The AOD settings UI (com.miui.aod) shows the stale wording
     * "当前息屏样式仅支持在外屏生效" (string/aod_setting_fold_full_aod_summary) which is
     * resolved from XML at inflation time, so no code reference exists to hook. Intercept
     * TextView#setText instead and swap that wording for the takeover notice while the
     * module is enabled.
     */
    private fun hookSettingsText(): Boolean {
        return runCatching {
            val textView = Class.forName(
                "android.widget.TextView", false, ClassLoader.getSystemClassLoader()
            )
            val setText = textView.getMethod("setText", CharSequence::class.java)
            hook(setText).intercept { chain ->
                val arg = runCatching { chain.getArg(0) }.getOrNull()
                if (arg is CharSequence && arg.toString() == outerScreenOnlyHint()) {
                    refreshEnabledIfStale()
                    if (enabled) return@intercept chain.proceedWith(TAKEOVER_TEXT)
                }
                chain.proceed()
            }
            Log.i(TAG, "settings text hook installed")
        }.onFailure { Log.w(TAG, "settings text hook failed", it) }.isSuccess
    }

    private fun outerScreenOnlyHint(): String? {
        cachedHint?.let { return it }
        val ctx = hostContext() ?: return null
        cachedHint = runCatching { ctx.getString(RES_FOLD_FULL_AOD_SUMMARY) }.getOrNull()
        return cachedHint
    }

    private fun hookSystemUiGate(): Boolean {
        return runCatching {
            val clazz = Class.forName(TARGET_CLASS, false, pendingLoaders.first())
            val method = clazz.getMethod(TARGET_METHOD)
            Log.i(TAG, "resolved $clazz#$TARGET_METHOD")
            hook(method).intercept { chain ->
                refreshEnabledIfStale()
                if (enabled) true else chain.proceed()
            }
            Log.i(TAG, "systemui hook installed enabled=$enabled")
        }.onFailure { Log.e(TAG, "systemui hook failed", it) }.isSuccess
    }

    /**
     * The MIUI AOD plugin (`com.miui.aod.*`) lives in a separate APK loaded by its own
     * classloader, invisible from the SystemUI default classloader. Try the candidate
     * loaders first; the reliable loader is discovered from the live plugin instance
     * (`MiuiDozeService.mDozePlugin`) on the first dream start, see hookDozeServiceObserver.
     */
    private fun hookPluginGates(loaders: List<ClassLoader>): Int {
        val utils = loaders.mapNotNull { loader ->
            runCatching { Class.forName(PLUGIN_UTILS_CLASS, false, loader) }.getOrNull()
        }.firstOrNull()
        if (utils == null) {
            Log.w(TAG, "plugin ${PLUGIN_UTILS_CLASS} not resolvable, retrying later")
            return 0
        }

        var installed = 0
        runCatching {
            hook(utils.getMethod("isInnerScreenSupportFsAod")).intercept { chain ->
                refreshEnabledIfStale()
                if (enabled) true else chain.proceed()
            }
            installed++
        }.onFailure { Log.w(TAG, "hook isInnerScreenSupportFsAod failed", it) }
        runCatching {
            hook(utils.getMethod("isCurrentScreenSupportFsAod", Context::class.java)).intercept {
                chain ->
                refreshEnabledIfStale()
                if (enabled) true else chain.proceed()
            }
            installed++
        }.onFailure { Log.w(TAG, "hook isCurrentScreenSupportFsAod failed", it) }
        Log.i(TAG, "plugin hooks installed=$installed enabled=$enabled")
        return installed
    }

    /**
     * `MiuiDozeService#onDreamingStarted` fires at every dream start, before the AOD
     * init runnable runs `DozeHost#prepareAodViewAndShow`. Use it to grab the plugin
     * classloader from the plugin instance and install the plugin-side hooks in time.
     */
    private fun hookDozeServiceObserver(): Boolean {
        return runCatching {
            val clazz = Class.forName(DOZE_SERVICE_CLASS, false, pendingLoaders.first())
            // DreamService#onDreamingStarted() takes no arguments here; the ViewGroup
            // overload only exists on the plugin interface.
            val method = clazz.getMethod(DOZE_SERVICE_METHOD)
            hook(method).intercept { chain ->
                ensurePluginHooks(chain.thisObject)
                chain.proceed()
            }
            Log.i(TAG, "doze service observer installed")
        }.onFailure { Log.w(TAG, "doze service observer failed", it) }.isSuccess
    }

    private fun ensurePluginHooks(dozeService: Any?) {
        awaitingDream = false
        if (pluginHooks > 0 || dozeService == null) return
        val pluginLoader = runCatching {
            val field = dozeService.javaClass.getDeclaredField("mDozePlugin")
            field.isAccessible = true
            (field.get(dozeService))?.javaClass?.classLoader
        }.getOrNull()
        val loaders = (listOfNotNull(pluginLoader) + pendingLoaders).distinct()
        pluginHooks = hookPluginGates(loaders)
        if (pluginHooks > 0) {
            Log.i(TAG, "plugin hooks installed via doze service loader")
        }
    }

    private fun postSetup(context: Context, packageName: String) {
        reload(context)
        if (packageName == TARGET_PACKAGE && Application.getProcessName() == TARGET_PACKAGE) {
            ModuleConfig.markHookActive(context)
        }
        Log.i(TAG, "settings applied enabled=$enabled pluginHooks=$pluginHooks")
        if (packageName == TARGET_PACKAGE && pluginHooks == 0) {
            val extra = buildList {
                hostContext()?.classLoader?.let { add(it) }
                pendingLoaders.firstOrNull()?.let { default ->
                    runCatching { Class.forName(TARGET_CLASS, false, default).classLoader }
                        .getOrNull()?.let { add(it) }
                }
            }.distinct()
            pluginHooks = hookPluginGates((pendingLoaders + extra).distinct())
            Log.i(TAG, "plugin hook retry installed=$pluginHooks")
        }
        runCatching { registerRefreshReceiver(context, packageName) }
            .onFailure { Log.w(TAG, "refresh receiver unavailable, falling back to polling", it) }
    }

    private fun reload(context: Context): Boolean {
        lastRefreshAt = SystemClock.uptimeMillis()
        enabled = ModuleConfig.readEnabled(context) ?: return false
        return true
    }

    /** Poll the enabled flag at most once per REFRESH_TTL_MS (receiver may be unavailable). */
    private fun refreshEnabledIfStale() {
        val now = SystemClock.uptimeMillis()
        if (now - lastRefreshAt < REFRESH_TTL_MS) return
        val context = hostContext ?: return
        reload(context)
    }

    private fun registerRefreshReceiver(context: Context, packageName: String) {
        val isMainProcess = Application.getProcessName() == packageName
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (!reload(ctx) || !isMainProcess || !isOrderedBroadcast) return
                resultCode = when {
                    packageName == TARGET_PACKAGE -> HookStatus.systemUi(systemUiGate, awaitingDream, pluginHooks)
                    settingsText -> HookStatus.READY
                    else -> HookStatus.UNSUPPORTED
                }.resultCode
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(ModuleConfig.ACTION_REFRESH),
            ModuleConfig.REFRESH_PERMISSION, null, ContextCompat.RECEIVER_EXPORTED,
        )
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
        const val TARGET_PACKAGE = BridgePolicy.SYSTEM_UI
        const val TARGET_CLASS = "com.android.keyguard.injector.DozeServiceHostInjector"
        const val TARGET_METHOD = "isCurrentScreenFullAodEnabled"
        const val SETTINGS_PACKAGE = ModuleConfig.AOD_SETTINGS
        /** com.miui.aod string/aod_setting_fold_full_aod_summary resource id. */
        const val RES_FOLD_FULL_AOD_SUMMARY = 0x7f120080
        const val TAKEOVER_TEXT = "设置已被接管，内屏跟随设置"
        const val DOZE_SERVICE_CLASS = "com.android.keyguard.doze.MiuiDozeService"
        const val DOZE_SERVICE_METHOD = "onDreamingStarted"
        const val PLUGIN_UTILS_CLASS = "com.miui.aod.Utils"
        const val REFRESH_TTL_MS = 3000L

        @Volatile
        private var enabled: Boolean = true
    }
}
