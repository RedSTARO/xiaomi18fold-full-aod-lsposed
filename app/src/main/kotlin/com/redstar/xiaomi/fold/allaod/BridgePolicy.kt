package com.redstar.xiaomi.fold.allaod

internal object BridgePolicy {
    const val SYSTEM_UI = "com.android.systemui"

    fun canSetEnabled(callerUid: Int, moduleUid: Int): Boolean = callerUid == moduleUid

    fun canReportHook(callerUid: Int, callerPackage: String?, systemUiUid: Int?): Boolean =
        callerPackage == SYSTEM_UI && callerUid == systemUiUid
}
