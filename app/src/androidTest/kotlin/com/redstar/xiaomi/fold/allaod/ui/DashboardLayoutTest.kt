package com.redstar.xiaomi.fold.allaod.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.redstar.xiaomi.fold.allaod.HookStatus
import com.redstar.xiaomi.fold.allaod.Scope
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

/** Render fake state: these tests never change system settings, launch su or restart a host. */
@OptIn(ExperimentalTestApi::class)
class DashboardLayoutTest {
    @get:Rule val compose = createComposeRule()
    private var opened: Panel? = null
    private var restarts = 0

    private fun showDashboard(size: DpSize, scale: Float, dark: Boolean = false) {
        compose.setContent {
            DeviceConfigurationOverride(
                DeviceConfigurationOverride.ForcedSize(size) then DeviceConfigurationOverride.FontScale(scale),
            ) {
                MiuixTheme(colors = if (dark) darkColorScheme() else lightColorScheme()) {
                    var confirming by remember { mutableStateOf(false) }
                    Dashboard(
                        state = DashboardState(
                            enabled = true, launcherVisible = true,
                            reports = Scope.entries.associateWith { HookStatus.READY },
                        ),
                        appearance = Appearance.SYSTEM,
                        refreshing = false, restarting = false, saving = false,
                        messages = remember { SnackbarHostState() },
                        onRefresh = {}, onEnabled = {}, onLauncher = {}, onAppearance = {},
                        onShow = { opened = it }, onOpenAod = {}, onRestart = { confirming = true },
                    )
                    RestartDialog(confirming, onDismiss = { confirming = false }, onConfirm = {
                        confirming = false
                        restarts++
                    })
                }
            }
        }
    }

    @Test fun largeTextOnFoldedPhoneRetainsTheTwoSwitches() {
        showDashboard(DpSize(320.dp, 640.dp), 2f)
        compose.onNodeWithContentDescription("使用说明").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(Panel.GUIDE, opened) }
        compose.onNodeWithText("模块已激活").assertIsDisplayed()
        listOf("启用内屏全屏 AOD", "显示桌面图标").forEach {
            compose.onNodeWithContentDescription(it, substring = true)
                .performScrollTo().assertIsDisplayed().assertIsEnabled().assertIsOn()
        }
        compose.onNodeWithText("关于模块").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(Panel.ABOUT, opened) }
    }

    @Test fun darkLandscapeDisplaysReadingsBesideControls() {
        showDashboard(DpSize(915.dp, 412.dp), 1f, dark = true)
        val title = compose.onNodeWithText("模块已激活").assertIsDisplayed().fetchSemanticsNode()
        val readings = compose.onNodeWithText("系统状态").assertIsDisplayed().fetchSemanticsNode()
        check(readings.boundsInRoot.left > title.boundsInRoot.right)
        compose.onNodeWithText("重启系统界面").performScrollTo().assertIsDisplayed()
    }

    @Test fun largeScreenShowsSystemSettingsAndStatusDetails() {
        showDashboard(DpSize(840.dp, 1100.dp), 1f)
        compose.onNodeWithText("息屏设置").assertIsDisplayed()
        compose.onNodeWithText("全屏支持").assertIsDisplayed()
        compose.onNodeWithText("模块已激活").performClick()
        compose.runOnIdle { assertEquals(Panel.STATUS, opened) }
        compose.onNodeWithText("关于模块").performScrollTo().assertIsDisplayed()
    }

    @Test fun restartRequiresExplicitConfirmationAndCanBeCancelled() {
        showDashboard(DpSize(375.dp, 812.dp), 1f)
        compose.onNodeWithText("重启系统界面").performScrollTo().performClick()
        compose.onNodeWithText("重启系统界面？").assertIsDisplayed()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(0, restarts) }
        compose.onNodeWithText("重启系统界面").performScrollTo().performClick()
        compose.onNodeWithText("重启").performClick()
        compose.runOnIdle { assertEquals(1, restarts) }
    }
}
