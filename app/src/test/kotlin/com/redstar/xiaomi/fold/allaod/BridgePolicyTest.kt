package com.redstar.xiaomi.fold.allaod

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BridgePolicyTest {
    private val moduleUid = 10343
    private val systemUiUid = 10064

    @Test fun onlyModuleCanWriteTheSwitch() {
        assertTrue(BridgePolicy.canSetEnabled(moduleUid, moduleUid))
        listOf(0, 1000, 2000, systemUiUid, 10344).forEach {
            assertFalse(BridgePolicy.canSetEnabled(it, moduleUid))
        }
    }

    @Test fun hookReportNeedsBothSystemUiIdentityAndVerifiedPackage() {
        val name = "com.android.systemui"
        assertTrue(BridgePolicy.canReportHook(systemUiUid, name, systemUiUid))
        assertFalse(BridgePolicy.canReportHook(moduleUid, name, systemUiUid))
        assertFalse(BridgePolicy.canReportHook(1000, "com.miui.aod", systemUiUid))
        assertFalse(BridgePolicy.canReportHook(systemUiUid, "com.miui.aod", systemUiUid))
        assertFalse(BridgePolicy.canReportHook(systemUiUid, null, systemUiUid))
        assertFalse(BridgePolicy.canReportHook(systemUiUid, name, null))
    }
}
