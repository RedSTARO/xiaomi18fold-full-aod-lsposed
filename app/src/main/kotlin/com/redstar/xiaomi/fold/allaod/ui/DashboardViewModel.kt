package com.redstar.xiaomi.fold.allaod.ui

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.redstar.settings.Launcher
import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.ModuleConfig
import com.redstar.xiaomi.fold.allaod.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal class DashboardViewModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    var appearance by mutableStateOf(readAppearance())
        private set
    var dashboard by mutableStateOf(DashboardState())
        private set
    var refreshing by mutableStateOf(false)
        private set
    var restarting by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set

    private var refreshJob: Job? = null
    private val events = Channel<String>(Channel.CONFLATED)
    val messages = events.receiveAsFlow()

    private fun readAppearance(): Appearance {
        val name = prefs.getString("theme", null)
        return Appearance.entries.firstOrNull { it.name == name } ?: Appearance.SYSTEM
    }

    fun selectAppearance(value: Appearance) {
        prefs.edit { putString("theme", value.name) }
        appearance = value
    }

    fun setEnabled(value: Boolean) = save("无法保存开关，请稍后重试") {
        check(ModuleConfig.setEnabled(app, value))
    }

    fun setLauncherVisible(value: Boolean) = save("无法更改桌面图标，请稍后重试") {
        Launcher.setVisible(app, value)
    }

    private fun save(error: String, change: () -> Unit) {
        if (saving) return
        saving = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { change() }
            } catch (_: RuntimeException) {
                events.trySend(error)
            } finally {
                saving = false
            }
            refresh()
        }
    }

    fun refresh(manual: Boolean = false) {
        appearance = readAppearance()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            refreshing = manual
            val snapshot = withContext(Dispatchers.IO) { readState() }
            dashboard = snapshot
            if (snapshot.enabled == null || snapshot.launcherVisible == null) {
                events.trySend("部分设置读取失败，请稍后刷新")
            }
            val reports = coroutineScope {
                Scope.entries.map { async { it to probe(it) } }.awaitAll().toMap()
            }
            dashboard = dashboard.copy(reports = reports)
            if (manual && snapshot.enabled != null && snapshot.launcherVisible != null) {
                delay(350)
                events.trySend("已刷新，${dashboard.readyCount} 个作用域已加载")
            }
            refreshing = false
        }
    }

    private fun readState(): DashboardState {
        val resolver = app.contentResolver
        fun secure(key: String) = runCatching { Settings.Secure.getInt(resolver, key) }.getOrNull()
        return DashboardState(
            enabled = ModuleConfig.readEnabled(app),
            launcherVisible = runCatching { Launcher.visible(app) }.getOrNull(),
            hasHookRecord = ModuleConfig.isHookActive(app),
            readings = AodReadings(
                fullscreen = secure("full_screen_aod_on"),
                supported = secure("full_screen_aod_support"),
                alwaysOn = secure("doze_always_on"),
                userFold = runCatching { Settings.Global.getInt(resolver, "user_fold") }.getOrNull(),
            ),
        )
    }

    // A package-scoped ordered broadcast only reaches a running hook. It never starts
    // Settings, requires no root, and cannot make a previous process appear active.
    private suspend fun probe(scope: Scope): HookStatus = withTimeoutOrNull(1800L) {
        suspendCancellableCoroutine { continuation ->
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (continuation.isActive) continuation.resume(HookStatus.fromResult(resultCode))
                }
            }
            try {
                val intent = Intent(ModuleConfig.ACTION_REFRESH).setPackage(scope.packageName)
                    .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY or Intent.FLAG_RECEIVER_FOREGROUND)
                app.sendOrderedBroadcast(intent, null, receiver, null, HookStatus.NO_REPLY.resultCode, null, null)
            } catch (_: SecurityException) {
                continuation.resume(HookStatus.NO_REPLY)
            }
        }
    } ?: HookStatus.NO_REPLY

    fun restartSystemUi() {
        if (restarting) return
        restarting = true
        viewModelScope.launch {
            try {
                val failure = withContext(Dispatchers.IO) { stopSystemUi() }
                events.trySend(failure ?: "系统界面正在重新启动")
                if (failure == null) {
                    refreshJob?.cancel()
                    refreshing = false
                    dashboard = dashboard.copy(reports = emptyMap())
                    delay(3500)
                }
                refresh()
            } finally {
                restarting = false
            }
        }
    }

    // The confirmed action never accepts a command or target from an Intent or provider.
    private fun stopSystemUi(): String? = try {
        val process = ProcessBuilder("su", "-c", "killall com.android.systemui")
            .redirectErrorStream(true)
            .redirectOutput(java.io.File("/dev/null"))
            .start()
        try {
            when {
                !process.waitFor(15, TimeUnit.SECONDS) -> "请求超时，请检查 Root 授权"
                process.exitValue() != 0 -> "操作未完成，请检查 Root 授权或应用是否运行"
                else -> null
            }
        } finally {
            process.destroy()
        }
    } catch (_: IOException) {
        "无法调用 su，请检查 Root 环境"
    } catch (_: SecurityException) {
        "未获得 Root 权限"
    }
}
