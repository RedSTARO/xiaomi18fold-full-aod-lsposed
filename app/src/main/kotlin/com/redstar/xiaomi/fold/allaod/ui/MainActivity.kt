package com.redstar.xiaomi.fold.allaod.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.redstar.xiaomi.fold.allaod.ModuleConfig
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

class MainActivity : ComponentActivity() {
    private val model: DashboardViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = when (model.appearance) {
                Appearance.SYSTEM -> isSystemInDarkTheme()
                Appearance.LIGHT -> false
                Appearance.DARK -> true
            }
            val view = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            val colors = remember(dark) {
                if (dark) darkColorScheme(
                    onBackgroundVariant = Color(0xFFA5ABBD),
                    onSurfaceVariantSummary = Color(0xFFA8A8AD),
                    onSurfaceVariantActions = Color(0xFF99999F),
                ) else lightColorScheme(
                    onBackgroundVariant = Color(0xFF646C80),
                    onSurfaceVariantSummary = Color(0xFF676972),
                    onSurfaceVariantActions = Color(0xFF737680),
                )
            }
            MiuixTheme(colors = colors) { ModuleApp() }
        }
    }

    @Composable
    private fun ModuleApp() {
        var sheet by rememberSaveable { mutableStateOf<Panel?>(null) }
        var confirm by rememberSaveable { mutableStateOf(false) }
        val messages = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        LifecycleResumeEffect(Unit) {
            model.refresh()
            onPauseOrDispose { }
        }
        LaunchedEffect(messages) {
            model.messages.collectLatest { messages.showSnackbar(it) }
        }
        fun open(intent: Intent) {
            sheet = null
            try {
                startActivity(intent)
            } catch (_: android.content.ActivityNotFoundException) {
                coroutineScope.launch { messages.showSnackbar("未找到可以打开此页面的应用") }
            } catch (_: SecurityException) {
                coroutineScope.launch { messages.showSnackbar("系统不允许打开此页面") }
            }
        }
        fun openAod() = open(Intent("com.miui.aod.Setting").setPackage(ModuleConfig.AOD_SETTINGS))

        Dashboard(
            state = model.dashboard,
            appearance = model.appearance,
            refreshing = model.refreshing,
            restarting = model.restarting,
            saving = model.saving,
            messages = messages,
            onRefresh = { model.refresh(manual = true) },
            onEnabled = model::setEnabled,
            onLauncher = model::setLauncherVisible,
            onAppearance = model::selectAppearance,
            onShow = { sheet = it },
            onOpenAod = ::openAod,
            onRestart = { confirm = true },
        )
        ModuleSheets(
            panel = sheet,
            state = model.dashboard,
            onDismiss = { sheet = null },
            onOpenAod = ::openAod,
            onOpenProject = { path -> open(Intent(Intent.ACTION_VIEW, (PROJECT + path).toUri())) },
        )
        RestartDialog(
            show = confirm,
            onDismiss = { confirm = false },
            onConfirm = {
                confirm = false
                model.restartSystemUi()
            },
        )
    }

    private companion object {
        const val PROJECT = "https://github.com/RedSTARO/xiaomi18fold-full-aod-lsposed"
    }
}
