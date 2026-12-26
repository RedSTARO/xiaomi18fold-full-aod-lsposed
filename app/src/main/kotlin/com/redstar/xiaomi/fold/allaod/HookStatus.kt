package com.redstar.xiaomi.fold.allaod

internal enum class Scope(val packageName: String) {
    SYSTEM_UI(BridgePolicy.SYSTEM_UI),
    SETTINGS(ModuleConfig.AOD_SETTINGS),
}

/** An ordered reply describes this process only. The plugin loads lazily at dream start. */
internal enum class HookStatus(val resultCode: Int) {
    NO_REPLY(0), PARTIAL(1), READY(2), UNSUPPORTED(3), WAITING_PLUGIN(4);

    companion object {
        fun fromResult(code: Int) = entries.firstOrNull { it.resultCode == code } ?: NO_REPLY

        fun systemUi(gate: Boolean, awaitingDream: Boolean, pluginHooks: Int): HookStatus = when {
            !gate -> UNSUPPORTED
            pluginHooks == 2 -> READY
            pluginHooks == 0 && awaitingDream -> WAITING_PLUGIN
            else -> PARTIAL
        }
    }
}
