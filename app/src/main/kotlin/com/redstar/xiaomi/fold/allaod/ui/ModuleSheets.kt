package com.redstar.xiaomi.fold.allaod.ui

import android.content.ClipData
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.redstar.xiaomi.fold.allaod.BuildConfig
import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.R
import com.redstar.xiaomi.fold.allaod.Scope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Close
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog

internal enum class Panel(val title: String) { GUIDE("使用说明"), STATUS("模块状态"), ABOUT("关于模块") }

@Composable
internal fun ModuleSheets(
    panel: Panel?,
    state: DashboardState,
    onDismiss: () -> Unit,
    onOpenAod: () -> Unit,
    onOpenProject: (String) -> Unit,
) {
    Panel.entries.forEach { page ->
        WindowBottomSheet(
            show = panel == page,
            title = page.title,
            backgroundColor = MiuixTheme.colorScheme.surface,
            onDismissRequest = onDismiss,
            endAction = {
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(MiuixIcons.Basic.Close, "关闭${page.title}", Modifier.size(22.dp))
                }
            },
        ) {
            Column(
                modifier = Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())
                    .fillMaxWidth().padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (page) {
                    Panel.GUIDE -> Guide(onOpenAod)
                    Panel.STATUS -> ScopeDetails(state, onOpenAod)
                    Panel.ABOUT -> About(state, onOpenProject)
                }
            }
        }
    }
}

@Composable
private fun Guide(onOpenAod: () -> Unit) {
    Explanation("启用模块", "在 LSPosed 中勾选系统界面和息屏显示。首次安装或更新后，点首页的「重启系统界面」并确认，再重新打开息屏设置。")
    Explanation("让内屏跟随外屏", "在系统息屏设置中开启息屏显示，选择全屏样式。打开「启用内屏全屏 AOD」，展开手机并锁屏一次，再解锁查看状态。")
    Explanation("始终显示和智能显示", "两种模式都支持内屏。智能显示会检测注视，手机平放时可能不亮，请拿起手机看向屏幕再试。")
    Explanation("恢复默认行为", "关闭模块开关，再次锁屏后内屏将按系统原有规则显示。系统的息屏开关和样式不会被修改。")
    PrimaryAction("打开息屏设置", onOpenAod)
}

@Composable
private fun ScopeDetails(state: DashboardState, onOpenAod: () -> Unit) {
    Card {
        Scope.entries.forEach { target ->
            BasicComponent(
                title = target.label,
                summary = target.packageName,
                endActions = { ValueLabel(state.reports[target].label) },
            )
        }
    }
    Explanation(state.status.title, when (state.status) {
        ModuleState.READY -> "系统界面已加载内屏和息屏插件功能，息屏设置也已响应。实际显示效果取决于系统息屏开关和样式。"
        ModuleState.CHECKING -> "正在查询系统界面和息屏显示的加载情况。"
        ModuleState.DISABLED -> "开关已关闭。即使进程已经加载模块，内屏仍按系统原有规则显示。"
        else -> statusAdvice(state)
    })
    Explanation("首次安装或更新", "在 LSPosed 中确认以上两个作用域，从首页重启系统界面。选择全屏息屏样式后锁屏一次，解锁后返回刷新。")
    Explanation("系统读数", state.readings.diagnostics)
    Explanation("历史注入记录", if (state.hasHookRecord) "曾收到注入记录。当前加载情况以上方进程响应为准。" else "尚未收到注入记录。")
    PrimaryAction("打开息屏设置", onOpenAod)
}

private fun statusAdvice(state: DashboardState): String = buildList {
    if (state.enabled == null) add("无法读取模块开关，请返回首页刷新。")
    if (state.reports[Scope.SYSTEM_UI] == HookStatus.WAITING_PLUGIN) {
        add("息屏插件会在首次息屏时加载。请先启用系统全屏息屏，锁屏一次再解锁，返回首页刷新。")
    }
    if (state.reports[Scope.SYSTEM_UI] == HookStatus.NO_REPLY) {
        add("系统界面未响应。请确认 LSPosed 中已勾选系统界面，并重启该应用进程。")
    }
    if (state.reports[Scope.SETTINGS] == HookStatus.NO_REPLY) {
        add("息屏设置可能未运行。打开一次再返回模块刷新。此作用域只负责设置页文案。")
    }
    if (state.reports.values.any { it == HookStatus.PARTIAL || it == HookStatus.UNSUPPORTED }) {
        add("部分功能未能加载，系统版本可能不兼容。可在「关于模块」中复制诊断信息并反馈。")
    }
}.joinToString("\n")

@Composable
private fun About(state: DashboardState, onOpenProject: (String) -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val version = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
    val appName = stringResource(R.string.app_name)
    val device = "${Build.MANUFACTURER} ${Build.MODEL}"
    val android = "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}"
    val diagnostics = buildString {
        appendLine("$appName $version")
        appendLine("$device · $android")
        appendLine(Build.DISPLAY)
        appendLine("模块：${state.status.title}")
        Scope.entries.forEach { appendLine("${it.label}：${state.reports[it].label}") }
        append(state.readings.diagnostics)
    }
    Card {
        BasicComponent(title = appName, summary = "$version · RedSTARO")
        BasicComponent(title = device, summary = "$android\n${Build.DISPLAY}")
    }
    Card {
        ArrowPreference(title = "项目主页", endActions = { ValueLabel("GitHub") }, onClick = { onOpenProject("") })
        ArrowPreference(title = "版本更新", onClick = { onOpenProject("/releases") })
        ArrowPreference(title = "反馈问题", onClick = { onOpenProject("/issues") })
        ArrowPreference(title = "第三方许可", endActions = { ValueLabel("MIT") }, onClick = {
            onOpenProject("/blob/master/app/src/main/assets/third-party-licenses.txt")
        })
    }
    Text("诊断信息包含机型、系统和模块版本、加载状态及四项系统读数，仅复制到剪贴板。", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    PrimaryAction(if (copied) "已复制诊断信息" else "复制诊断信息", onClick = {
        scope.launch {
            clipboard.setClipEntry(ClipData.newPlainText("诊断信息", diagnostics).toClipEntry())
            copied = true
        }
    })
}

@Composable
private fun Explanation(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, modifier = Modifier.semantics { heading() }, fontWeight = FontWeight.Medium)
        Text(body, style = MiuixTheme.textStyles.body2, lineHeight = 22.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun PrimaryAction(title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        text = title,
        modifier = modifier.fillMaxWidth(),
        minHeight = 48.dp,
        colors = ButtonDefaults.textButtonColorsPrimary(color = androidx.compose.ui.graphics.Color(0xFF1260DB)),
        onClick = onClick,
    )
}

@Composable
internal fun RestartDialog(show: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    WindowDialog(
        show = show,
        title = "重启系统界面？",
        summary = "状态栏和控制中心会短暂消失，随后自动恢复。此操作需要 Root 权限，不会重启手机。",
        onDismissRequest = onDismiss,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton("取消", onDismiss, Modifier.weight(1f), minHeight = 48.dp)
            PrimaryAction("重启", onConfirm, Modifier.weight(1f))
        }
    }
}
