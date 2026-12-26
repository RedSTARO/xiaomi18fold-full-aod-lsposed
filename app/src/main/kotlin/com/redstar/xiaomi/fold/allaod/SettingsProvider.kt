package com.redstar.xiaomi.fold.allaod

import android.content.Context
import com.redstar.settings.ModuleProvider
import com.redstar.settings.SettingsPage

/** RedSTAR can edit module preferences, never invoke the privileged restart action. */
class SettingsProvider : ModuleProvider() {
    override fun settings(context: Context) = SettingsPage(
        summary = "让小米 18 Fold 的内屏跟随系统全屏息屏样式。",
        guide = "在 LSPosed 中启用模块，勾选系统界面和息屏显示。首次安装或更新后，可在模块独立界面重启系统界面，再到系统息屏设置选择全屏样式。",
    ) {
        toggle(
            "enabled", "内屏显示", "启用内屏全屏 AOD",
            checked = checkNotNull(ModuleConfig.readEnabled(context)),
            summary = "展开后支持始终显示和智能显示，关闭后恢复系统原有行为",
        ) { value -> check(ModuleConfig.setEnabled(context, value)) }
    }
}
