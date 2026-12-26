package com.redstar.xiaomi.fold.allaod.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import com.redstar.xiaomi.fold.allaod.BuildConfig
import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.R
import com.redstar.xiaomi.fold.allaod.Scope
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun Dashboard(
    state: DashboardState,
    appearance: Appearance,
    refreshing: Boolean,
    restarting: Boolean,
    saving: Boolean,
    messages: SnackbarHostState,
    onRefresh: () -> Unit,
    onEnabled: (Boolean) -> Unit,
    onLauncher: (Boolean) -> Unit,
    onAppearance: (Appearance) -> Unit,
    onShow: (Panel) -> Unit,
    onOpenAod: () -> Unit,
    onRestart: () -> Unit,
) {
    val bar = MiuixScrollBehavior()
    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val compact = with(density) { window.height.toDp() < 480.dp || fontScale > 1.5f }
    val wide = with(density) { window.width.toDp() >= 720.dp && fontScale < 1.3f }
    val actions = @Composable {
        val angle by animateFloatAsState(if (refreshing) 360f else 0f, tween(if (refreshing) 350 else 0))
        IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp), enabled = !refreshing) {
            Icon(painterResource(R.drawable.ic_refresh), "刷新模块状态", Modifier.size(24.dp).rotate(angle))
        }
        IconButton(onClick = { onShow(Panel.GUIDE) }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(R.drawable.ic_guide), "使用说明", Modifier.size(24.dp))
        }
    }
    Scaffold(
        topBar = {
            val title = stringResource(R.string.app_name)
            if (compact) {
                SmallTopAppBar(title = title, scrollBehavior = bar, actions = { actions() })
            } else {
                TopAppBar(title = title, scrollBehavior = bar, actions = { actions() })
            }
        },
        snackbarHost = { SnackbarHost(messages) },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().overScrollVertical()
                .nestedScroll(bar.nestedScrollConnection).consumeWindowInsets(insets),
            contentPadding = insets,
            horizontalAlignment = Alignment.CenterHorizontally,
            overscrollEffect = null,
        ) {
            item {
                val section = Modifier.widthIn(max = if (wide) 1024.dp else 600.dp).fillMaxWidth()
                    .padding(horizontal = if (wide) 24.dp else 12.dp).padding(top = 8.dp, bottom = 24.dp)
                val controls = @Composable {
                    StatusCard(state) { onShow(Panel.STATUS) }
                    Spacer(Modifier.height(12.dp))
                    Card {
                        SettingSwitch(
                            title = "启用内屏全屏 AOD",
                            checked = state.enabled == true,
                            enabled = state.enabled != null && !saving,
                            onChange = onEnabled,
                        )
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        ArrowPreference(
                            title = "息屏设置",
                            endActions = { ValueLabel(state.readings.alwaysOn.label) },
                            onClick = onOpenAod,
                        )
                    }
                }
                val management = @Composable {
                    SectionTitle("作用域管理")
                    Card {
                        ArrowPreference(
                            title = "重启系统界面",
                            endActions = {
                                ValueLabel(if (restarting) "处理中…" else state.reports[Scope.SYSTEM_UI].label)
                            },
                            enabled = !restarting,
                            onClick = onRestart,
                        )
                        ArrowPreference(
                            title = "息屏显示",
                            endActions = { ValueLabel(state.reports[Scope.SETTINGS].label) },
                            onClick = { onShow(Panel.STATUS) },
                        )
                    }
                    SectionTitle("更多")
                    Card {
                        WindowDropdownPreference(
                            title = "外观",
                            items = listOf("跟随系统", "浅色", "深色"),
                            selectedIndex = appearance.ordinal,
                            onSelectedIndexChange = { onAppearance(Appearance.entries[it]) },
                        )
                        SettingSwitch(
                            title = "显示桌面图标",
                            summary = "隐藏后仍可从 RedSTAR 或 LSPosed 打开",
                            checked = state.launcherVisible == true,
                            enabled = state.launcherVisible != null && !saving,
                            onChange = onLauncher,
                        )
                        ArrowPreference(
                            title = "关于模块",
                            endActions = { ValueLabel("v${BuildConfig.VERSION_NAME}") },
                            onClick = { onShow(Panel.ABOUT) },
                        )
                    }
                }
                if (wide) {
                    Row(section, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Column(Modifier.weight(1f)) { controls(); management() }
                        Column(Modifier.weight(1f)) { SystemReadings(state.readings, true) }
                    }
                } else {
                    Column(section) {
                        controls()
                        SystemReadings(state.readings, false)
                        management()
                    }
                }
            }
        }
    }
}

@Composable
private fun SystemReadings(readings: AodReadings, wide: Boolean) {
    SectionTitle("系统状态", wide)
    Card {
        ReadingRow("全屏息屏", "当前的系统样式开关", readings.fullscreen.label,
            R.drawable.ic_fullscreen, Color(0xFF246FEE))
        ReadingRow("全屏支持", "系统报告的全屏显示能力", when (readings.supported) {
            1 -> "支持"
            0 -> "不支持"
            else -> "未知"
        }, R.drawable.ic_support, Color(0xFF009D83))
        ReadingRow("息屏开关", "由系统息屏设置控制", readings.alwaysOn.label,
            R.drawable.ic_clock, Color(0xFFCB6418))
    }
}

@Composable
private fun ReadingRow(title: String, summary: String, value: String, @DrawableRes icon: Int, color: Color) {
    BasicComponent(
        title = title,
        summary = summary,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        startAction = if (LocalDensity.current.fontScale >= 1.5f) null else {
            {
                Box(
                    Modifier.padding(end = 4.dp).size(32.dp).background(color, RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(icon), null, Modifier.size(21.dp), Color.White)
                }
            }
        },
        endActions = { ValueLabel(value) },
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    summary: String? = null,
    onChange: (Boolean) -> Unit,
) {
    // Expose the full row as a single named, checked switch rather than two focus stops.
    SwitchPreference(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = listOfNotNull(title, summary).joinToString("，")
            role = Role.Switch
            toggleableState = ToggleableState(checked)
            if (enabled) onClick { onChange(!checked); true } else disabled()
        },
        title = title,
        summary = summary,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
    )
}

@Composable
private fun SectionTitle(title: String, first: Boolean = false) {
    SmallTitle(
        text = title,
        modifier = Modifier.semantics { heading() },
        insideMargin = PaddingValues(start = 16.dp, top = if (first) 0.dp else 20.dp, bottom = 8.dp),
    )
}

@Composable
internal fun ValueLabel(text: String) {
    Text(text, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.body1)
}

private val Int?.label: String
    get() = when (this) {
        1 -> "已开启"
        0 -> "已关闭"
        else -> "未知"
    }

internal val Scope.label: String get() = if (this == Scope.SYSTEM_UI) "系统界面" else "息屏显示"

internal val HookStatus?.label: String
    get() = when (this) {
        HookStatus.READY -> "已加载"
        HookStatus.PARTIAL -> "部分加载"
        HookStatus.UNSUPPORTED -> "加载失败"
        HookStatus.NO_REPLY -> "未响应"
        HookStatus.WAITING_PLUGIN -> "待息屏"
        null -> "检测中…"
    }
