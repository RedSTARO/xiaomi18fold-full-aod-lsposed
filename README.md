# 内屏全屏 AOD（Xiaomi 18 Fold / LSPosed 模块）

通过 LSPosed（libxposed API 102 现代模块）为小米18 Fold（lhasa / 2608BPX34C，HyperOS 4 / Android 17）
开启**内屏全屏 AOD** 支持：展开状态下无论"始终显示"还是"智能显示"模式，内屏均可显示 AOD。

## 安装与使用

1. 安装 APK，在 LSPosed 中启用模块，确认作用域是**系统界面**（`com.android.systemui`）和**息屏显示**（`com.miui.aod`）。
2. 首次安装或更新后，打开模块，确认「启用内屏全屏 AOD」已开启。点「重启系统界面」并确认，授予 Root 权限。状态栏和控制中心会短暂消失，不会重启手机。取消确认不会执行命令。
3. 点「息屏设置」，在系统中开启息屏显示并选择全屏样式。展开手机锁屏一次，解锁后返回模块。智能显示可能需要看向屏幕；如果系统没有提供直接入口，请手动进入系统息屏设置。
4. 点顶部状态卡查看两个作用域的加载情况，右上角可刷新和查看说明。关闭模块开关后，内屏恢复系统默认行为；模块不修改系统息屏开关或样式。

**如何判断是否加载？** 首页在返回前台和手动刷新时，向两个正在运行的主进程分别查询。首次息屏前，插件可能尚未加载。若「息屏显示」未响应，先打开一次息屏设置，该进程只负责设置页文案。「模块已激活」表示两个进程报告加载成功，不代表显示效果已经实测。旧版的注入记录仅在详情里作为历史信息展示。

「系统状态」只读。状态卡内还可查看 `full_screen_aod_on`、`full_screen_aod_support`、`doze_always_on` 和 `user_fold` 原始读数，无法获取时显示「未知」。这版系统的 `user_fold` 对应通知折叠设置，并非铰链状态。点「关于模块 → 复制诊断信息」会把上述读数、机型、系统版本、模块版本和加载状态复制到剪贴板，不会自动上传。

## RedSTAR 管理器

模块可独立安装，无需 RedSTAR。独立设置页的「更多」可切换跟随系统、浅色、深色，或关闭「显示桌面图标」。
隐藏后，仍可从 LSPosed 或 RedSTAR 打开独立设置页并恢复桌面图标。
管理器内的设置桥只接受本应用或同签名的 `com.redstar.lsposed`，支持内屏开关、外观、桌面图标，
不提供执行命令、重启系统界面或任意写入偏好的接口。模块和管理器自行构建时须使用同一签名。
设置界面沿用 [WiFi 交互增强](https://github.com/RedSTARO/HyperOSWiFiEnhance_LSPosed) 的 Miuix 布局，适配折叠屏、大字体与横屏。模板与管理器协议代码的许可见 [第三方许可](app/src/main/assets/third-party-licenses.txt)。

## 根因

`/product/etc/device_features/lhasa.xml` 中：

```xml
<bool name="support_aod_fullscreen">true</bool>
<bool name="inner_screen_support_aod_fullscreen">false</bool>   <!-- 内屏被门禁 -->
```

该开关被**两处独立门禁**读取，必须全部绕过：

1. **SystemUI 侧**：`com.miui.utils.configs.MiuiConfigs` 的 `<clinit>` 将二者读入静态常量，
   `com.android.keyguard.injector.DozeServiceHostInjector#isCurrentScreenFullAodEnabled()` 据此门禁：

   ```java
   if (!mFullAodEnable) return false;
   if (isFoldLargeScreenAndNotPad(ctx) && !MiuiConfigs.INNER_SCREEN_SUPPORT_FULL_AOD) return false;  // 内屏命中
   return true;
   ```

2. **MIUI AOD 插件侧**（`com.miui.aod`，运行于 SystemUI 进程、独立 classloader）：
   `com.miui.aod.Utils` 的 `<clinit>` 经 `FeatureParser` 读同一键得到
   `INNER_SCREEN_SUPPORT_FULL_AOD`；`Utils#isCurrentScreenSupportFsAod(Context)`
   （`inLargeScreen && !isInnerScreenSupportFsAod -> false`）门禁实际绘制：
   `DozeHost#prepareAodViewAndShow` 在 false 时把 AOD 容器 `setTransitionAlpha(0)`，
   且 DozeMachine 收到 `setDozeScreenState(1)` 将面板推到 OFF —— 即"手动锁屏后纯黑"。
   外屏走同一路径但 `inLargeScreen=false`，故默认正常。

消费 SystemUI 门禁的调用链（静态分析自 classes.dex）：
`KeyguardPanelViewController.updateVisibility / wakeObserver / resetFullAodAniState`、
`MiuiFullAodManager$1.onDozingChanged`、`AnimationHelper`（时钟动画）、
`DisplayStateShaderController.needScreenOnAnimation`、`MiuiKeyguardWallPaperManager.needDelaySetWallPaper` 等。
`MiuiFullAodManager.fullAodEnable()` 链（`supportFullAod()`、`full_screen_aod_support`、`doze_always_on`）
不含内屏门禁；但插件侧 `Utils` 门禁独立存在，二者缺一不可。

## 实现

- 模块包名 `com.redstar.xiaomi.fold.allaod`，UI 使用 **Miuix（MIUIx Compose 组件库）**（Scaffold/TopAppBar/SwitchPreference/Card）。
- Hook（开关启用时 `intercept` 直接返回 `true`）：
  - `com.android.keyguard.injector.DozeServiceHostInjector#isCurrentScreenFullAodEnabled`；
  - `com.miui.aod.Utils#isInnerScreenSupportFsAod` 与 `#isCurrentScreenSupportFsAod(Context)`。
  插件类不在 SystemUI 默认 classloader 中：hook `MiuiDozeService#onDreamingStarted()`（无参，
  每次 dream 启动先于 AOD init runnable 触发），从其 `mDozePlugin` 实例取插件 classloader 再装插件 hook。
- 设置文案接管（scope 增加 `com.miui.aod`）：AOD 设置页的
  `string/aod_setting_fold_full_aod_summary`（"当前息屏样式仅支持在外屏生效"）由 XML 解析赋值、
  无代码引用可 hook，故在 `com.miui.aod` 进程 hook `android.widget.TextView#setText(CharSequence)`，
  开关启用时将该文案替换为"设置已被接管，内屏跟随设置"。
- 状态传递：SystemUI 内调用 `Settings.*` 会被平台以 attribution（"android"）拒绝，
  故模块自带 `ModuleContentProvider` 在 UI 与 SystemUI 之间传递开关/注入状态。仅本应用 UID
  可写开关，只有系统安装的 `com.android.systemui` 可上报注入记录，其他调用方只读；
  开关变更会通知两个目标包。接收器要求发送方持有签名权限；读取失败时保留上次的开关值，
  hook 执行时另有 3 秒 TTL 轮询兜底。
- 模块元数据：`META-INF/xposed/module.prop`（`minApiVersion=102`、`targetApiVersion=102`、`staticScope=true`）、
  `java_init.list`、`scope.list`（`com.android.systemui`、`com.miui.aod`）；API 依赖 `io.github.libxposed:api` 为 **compileOnly**
  （LSPosed 2.2.3 要求 API 类不得编译进模块 APK），`io.github.libxposed:service` 打包进 APK。
- 上下文：`onPackageLoaded` 处于 classloader 创建期，binder 调用的 attribution 异常且
  `createPackageContext` 会重入 `onPackageLoaded`；故上下文解析推迟到主线程 Handler
  （`currentApplication` 已就绪，attribution 正确）。

## 从源码构建与验证

准备 JDK 21、Gradle 9.4.1、Android SDK Platform 37 和 Build-Tools 37.0.0。设置 `ANDROID_HOME` 或本地 `local.properties`。如需代理，请将其配置在用户级 Gradle 属性中。

```bash
gradle :app:assembleDebug :app:test :app:lintDebug :app:lintRelease
gradle :app:assembleDebugAndroidTest
```

调试 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。当前工程的 `assembleRelease` 也使用本机调试签名；若对外发布，请自行配置正式签名。单元测试覆盖写权限、进程响应、插件延迟加载和系统读数格式。`assembleDebugAndroidTest` 仅编译仪器测试；在测试设备上运行 `gradle :app:connectedDebugAndroidTest` 可检查管理器契约、横竖屏布局、大字体和重启确认流程。界面测试使用模拟回调，不会重启系统界面。

旧版设备验证记录（非本次 UI 测试结果）：
- `aod_inner_fixed.png`：修复后展开内屏手动锁屏直接进入 AOD（时钟/日期/电量，壁纸压暗），
  与外屏默认 AOD 同款样式；状态序列与外屏一致（`setDozeScreenState 2 -> 4`，面板 DOZE 不再 OFF）。
- `lock_test.png`：仅 hook SystemUI 门禁时内屏锁屏仍纯黑（display OFF）。
- 智能显示模式受"注视检测"门控（设备平放桌面时不点亮属预期），需手持朝向面部确认。

## 注意事项

- **禁止重启设备**（项目约定）。安装和启用请使用 LSPosed 管理器，不要直接修改配置库。
- 可选：`scripts/deploy.sh "$TEST_SERIAL"` 只构建并安装调试模块。请先用 `adb devices` 选择已连接的目标并设置 `TEST_SERIAL`。脚本也接受 `ANDROID_SERIAL`，不指定设备则退出。
