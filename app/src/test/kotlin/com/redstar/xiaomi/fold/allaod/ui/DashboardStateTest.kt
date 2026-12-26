package com.redstar.xiaomi.fold.allaod.ui

import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.Scope
import org.junit.Assert.assertEquals
import org.junit.Test

class DashboardStateTest {
    private fun reports(systemUi: HookStatus, settings: HookStatus) =
        mapOf(Scope.SYSTEM_UI to systemUi, Scope.SETTINGS to settings)

    @Test fun historyCannotMakeAnUnloadedProcessLookActive() {
        val initial = DashboardState(enabled = true, hasHookRecord = true)
        assertEquals(ModuleState.CHECKING, initial.status)
        val waiting = initial.copy(reports = reports(HookStatus.NO_REPLY, HookStatus.NO_REPLY))
        assertEquals(ModuleState.WAITING, waiting.status)
        assertEquals(0, waiting.readyCount)
        val onlySettings = waiting.copy(reports = reports(HookStatus.NO_REPLY, HookStatus.READY))
        assertEquals(ModuleState.PARTIAL, onlySettings.status)
        assertEquals(1, onlySettings.readyCount)
    }

    @Test fun bothProcessesMustRespondAndTheMasterMustBeOn() {
        val ready = DashboardState(enabled = true, reports = reports(HookStatus.READY, HookStatus.READY))
        assertEquals(ModuleState.READY, ready.status)
        assertEquals(2, ready.readyCount)
        assertEquals(ModuleState.DISABLED, ready.copy(enabled = false).status)
        assertEquals(ModuleState.WAITING, ready.copy(enabled = null).status)
        assertEquals(ModuleState.PARTIAL, ready.copy(reports = reports(HookStatus.READY, HookStatus.NO_REPLY)).status)
        assertEquals(ModuleState.UNSUPPORTED, ready.copy(reports = reports(HookStatus.UNSUPPORTED, HookStatus.READY)).status)
    }

    @Test fun pluginDeferredUntilFirstDreamIsNotAConfirmedHook() {
        val pending = HookStatus.systemUi(gate = true, awaitingDream = true, pluginHooks = 0)
        assertEquals(HookStatus.WAITING_PLUGIN, pending)
        val dashboard = DashboardState(enabled = true, reports = reports(pending, HookStatus.READY))
        assertEquals(ModuleState.WAITING_PLUGIN, dashboard.status)
        assertEquals(HookStatus.PARTIAL, HookStatus.systemUi(true, false, 0))
        assertEquals(HookStatus.PARTIAL, HookStatus.systemUi(true, true, 1))
        assertEquals(HookStatus.UNSUPPORTED, HookStatus.systemUi(false, true, 2))
        assertEquals(HookStatus.READY, HookStatus.systemUi(true, false, 2))
        assertEquals(HookStatus.NO_REPLY, HookStatus.fromResult(99))
        for (status in HookStatus.entries) assertEquals(status, HookStatus.fromResult(status.resultCode))
    }

    @Test fun diagnosticsPreserveRawReadingsAndIdentifyMissingValues() {
        assertEquals(
            "full_screen_aod_on=1\nfull_screen_aod_support=0\ndoze_always_on=未知\nuser_fold=2",
            AodReadings(fullscreen = 1, supported = 0, userFold = 2).diagnostics,
        )
    }
}
