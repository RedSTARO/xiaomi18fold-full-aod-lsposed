package com.redstar.xiaomi.fold.allaod.ui

import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.redstar.xiaomi.fold.allaod.ModuleConfig
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * Module control UI built with the Miuix (MIUIx Compose) component library,
 * following the HyperOS design language.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val activity = this
        setContent {
            val controller = remember { ThemeController(ColorSchemeMode.System) }
            var enabled by remember { mutableStateOf(ModuleConfig.isEnabled(this)) }
            var hookActive by remember { mutableStateOf(ModuleConfig.isHookActive(this)) }
            var refreshTick by remember { mutableIntStateOf(0) }

            val fullAodOn = remember(refreshTick) { ModuleConfig.secureInt(this, "full_screen_aod_on", -1) }
            val fullAodSupport = remember(refreshTick) { ModuleConfig.secureInt(this, "full_screen_aod_support", -1) }
            val dozeAlwaysOn = remember(refreshTick) { ModuleConfig.secureInt(this, "doze_always_on", -1) }
            val userFold = remember(refreshTick) { Settings.Global.getInt(contentResolver, "user_fold", -99) }

            MiuixTheme(controller = controller) {
                Scaffold(topBar = { TopAppBar(title = "内屏全屏 AOD") }) { contentPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(contentPadding)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Card {
                            SwitchPreference(
                                checked = enabled,
                                onCheckedChange = { value ->
                                    enabled = value
                                    ModuleConfig.setEnabled(activity, value)
                                    ModuleConfig.notifyRefresh(activity)
                                    hookActive = ModuleConfig.isHookActive(activity)
                                },
                                title = "启用内屏全屏 AOD",
                                summary = "Hook DozeServiceHostInjector#isCurrentScreenFullAodEnabled 强制返回 true；重启 SystemUI 或重新解锁后生效",
                            )
                        }

                        SmallTitle(text = "状态")
                        Card {
                            Text(text = "Hook 注入：${if (hookActive) "是" else "否"}")
                            Text(text = "full_screen_aod_on=$fullAodOn  full_screen_aod_support=$fullAodSupport")
                            Text(text = "doze_always_on=$dozeAlwaysOn  user_fold=$userFold")
                            Text(text = "设备：${Build.MANUFACTURER} ${Build.MODEL}  ${Build.DISPLAY}")
                            Text(text = "作用域：com.android.systemui")
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    runCatching {
                                        Runtime.getRuntime()
                                            .exec(arrayOf("su", "-c", "killall com.android.systemui"))
                                            .waitFor()
                                    }
                                    hookActive = ModuleConfig.isHookActive(activity)
                                },
                            ) {
                                Text(text = "重启 SystemUI")
                            }
                            Button(
                                onClick = {
                                    refreshTick++
                                    hookActive = ModuleConfig.isHookActive(activity)
                                    enabled = ModuleConfig.isEnabled(activity)
                                },
                            ) {
                                Text(text = "刷新")
                            }
                        }
                    }
                }
            }
        }
    }
}
