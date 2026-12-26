package com.redstar.xiaomi.fold.allaod.ui

import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.Scope

internal enum class Appearance { SYSTEM, LIGHT, DARK }

internal enum class ModuleState { CHECKING, DISABLED, WAITING, WAITING_PLUGIN, PARTIAL, UNSUPPORTED, READY }

internal data class AodReadings(
    val fullscreen: Int? = null,
    val supported: Int? = null,
    val alwaysOn: Int? = null,
    val userFold: Int? = null,
) {
    // user_fold is the notification-fold preference, not the current hinge position.
    val diagnostics: String
        get() = buildString {
            appendLine("full_screen_aod_on=${fullscreen ?: "未知"}")
            appendLine("full_screen_aod_support=${supported ?: "未知"}")
            appendLine("doze_always_on=${alwaysOn ?: "未知"}")
            append("user_fold=${userFold ?: "未知"}")
        }
}

internal data class DashboardState(
    val enabled: Boolean? = null,
    val launcherVisible: Boolean? = null,
    val readings: AodReadings = AodReadings(),
    val hasHookRecord: Boolean = false,
    val reports: Map<Scope, HookStatus> = emptyMap(),
) {
    val readyCount get() = reports.values.count { it == HookStatus.READY }
    val status: ModuleState
        get() = when {
            enabled == false -> ModuleState.DISABLED
            reports.size != Scope.entries.size -> ModuleState.CHECKING
            enabled == null -> ModuleState.WAITING
            readyCount == Scope.entries.size -> ModuleState.READY
            reports[Scope.SYSTEM_UI] == HookStatus.UNSUPPORTED -> ModuleState.UNSUPPORTED
            reports[Scope.SYSTEM_UI] == HookStatus.WAITING_PLUGIN -> ModuleState.WAITING_PLUGIN
            reports.values.all { it == HookStatus.NO_REPLY } -> ModuleState.WAITING
            else -> ModuleState.PARTIAL
        }
}
