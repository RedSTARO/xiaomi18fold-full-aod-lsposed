package com.redstar.xiaomi.fold.allaod.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.R
import com.redstar.xiaomi.fold.allaod.Scope
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

internal val ModuleState.title: String
    get() = when (this) {
        ModuleState.CHECKING -> "正在检测"
        ModuleState.DISABLED -> "增强已关闭"
        ModuleState.WAITING_PLUGIN -> "等待首次息屏"
        ModuleState.WAITING -> "等待模块加载"
        ModuleState.PARTIAL -> "部分加载"
        ModuleState.UNSUPPORTED -> "加载失败"
        ModuleState.READY -> "模块已激活"
    }

private val DashboardState.summary: String
    get() = when (status) {
        ModuleState.CHECKING -> "正在查询两个作用域"
        ModuleState.DISABLED -> "内屏已恢复系统默认行为"
        ModuleState.WAITING_PLUGIN -> "锁屏一次，再返回刷新状态"
        ModuleState.WAITING -> if (enabled == null) "无法读取设置，请刷新重试" else "查看 LSPosed 作用域和启用步骤"
        ModuleState.PARTIAL -> when {
            reports[Scope.SYSTEM_UI] == HookStatus.NO_REPLY -> "请检查系统界面作用域"
            reports[Scope.SYSTEM_UI] == HookStatus.PARTIAL -> "息屏插件未完整加载"
            reports[Scope.SETTINGS] == HookStatus.NO_REPLY -> "请打开息屏设置再试"
            else -> "查看未加载的作用域"
        }
        ModuleState.UNSUPPORTED -> "请检查系统版本与模块兼容性"
        ModuleState.READY -> "系统界面和息屏显示均已加载"
    }

@Composable
internal fun StatusCard(state: DashboardState, onClick: () -> Unit) {
    val status = state.status
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val tones = when (status) {
        ModuleState.DISABLED -> Color(0xFF485467) to Color(0xFF637289)
        ModuleState.PARTIAL, ModuleState.WAITING, ModuleState.WAITING_PLUGIN -> Color(0xFF864414) to Color(0xFFAA5D10)
        ModuleState.UNSUPPORTED -> Color(0xFFA93037) to Color(0xFFC44143)
        else -> if (dark) Color(0xFF144CB9) to Color(0xFF1468DB) else Color(0xFF1052CE) to Color(0xFF126AEB)
    }
    val start by animateColorAsState(tones.first, tween(220))
    val end by animateColorAsState(tones.second, tween(220))
    Card(
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        colors = CardDefaults.defaultColors(color = start, contentColor = Color.White),
        pressFeedbackType = PressFeedbackType.Sink,
        onClick = onClick,
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().heightIn(min = 112.dp)
                .background(Brush.linearGradient(listOf(start, end))),
            contentAlignment = Alignment.CenterStart,
        ) {
            val showMark = maxWidth >= 300.dp && LocalDensity.current.fontScale < 1.5f
            // Concentric signal rings follow the mark, cropped by the card's own squircle.
            if (showMark) {
                Canvas(Modifier.matchParentSize()) {
                    val origin = Offset(size.width - 60.dp.toPx(), size.height / 2)
                    for (radius in listOf(46, 66, 89, 115)) {
                        drawCircle(Color.White.copy(alpha = 0.09f), radius.dp.toPx(), origin, style = Stroke(1.dp.toPx()))
                    }
                }
                Box(Modifier.align(Alignment.CenterEnd).size(120.dp, 96.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        painterResource(R.drawable.ic_launcher_foreground), null,
                        Modifier.fillMaxSize().graphicsLayer { scaleX = 1.24f; scaleY = 1.24f },
                        tint = Color.White.copy(alpha = 0.93f),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(start = 20.dp, end = if (showMark) 104.dp else 20.dp, top = 20.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(status.title, style = MiuixTheme.textStyles.title2, fontWeight = FontWeight.SemiBold)
                    Icon(MiuixIcons.Basic.ArrowRight, null, Modifier.size(9.dp, 14.dp), tint = Color.White)
                }
                Text(state.summary, style = MiuixTheme.textStyles.body2)
            }
        }
    }
}
