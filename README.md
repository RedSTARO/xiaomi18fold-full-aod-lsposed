# 内屏全屏 AOD（Xiaomi 18 Fold / LSPosed 模块）

通过 LSPosed（libxposed API 102 现代模块）为小米18 Fold（lhasa / 2608BPX34C，HyperOS 4 / Android 17）
开启**内屏全屏 AOD** 支持：展开状态下无论"始终显示"还是"智能显示"模式，内屏均可显示 AOD。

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
  故模块自带 `ModuleContentProvider`（无调用方校验）在 UI 与 SystemUI 之间传递开关/注入状态；
  hook 内另带 3s TTL 轮询兜底与广播刷新接收器。
- 模块元数据：`META-INF/xposed/module.prop`（`minApiVersion=102`、`targetApiVersion=102`、`staticScope=true`）、
  `java_init.list`、`scope.list`（`com.android.systemui`、`com.miui.aod`）；API 依赖 `io.github.libxposed:api` 为 **compileOnly**
  （LSPosed 2.2.3 要求 API 类不得编译进模块 APK），`io.github.libxposed:service` 打包进 APK。
- 上下文：`onPackageLoaded` 处于 classloader 创建期，binder 调用的 attribution 异常且
  `createPackageContext` 会重入 `onPackageLoaded`；故上下文解析推迟到主线程 Handler
  （`currentApplication` 已就绪，attribution 正确）。

## 部署与验证

用 `adb devices` 选择已授权的设备，设置 `TEST_SERIAL` 后运行 `scripts/deploy.sh "$TEST_SERIAL"`。公开脚本仅安装调试包，不读取或改写 LSPosed 配置库，不重启系统或框架。请在 LSPosed 管理器里选择作用域。

历史验证记录：
- `aod_inner_fixed.png`：修复后展开内屏手动锁屏直接进入 AOD（时钟/日期/电量，壁纸压暗），
  与外屏默认 AOD 同款样式；状态序列与外屏一致（`setDozeScreenState 2 -> 4`，面板 DOZE 不再 OFF）。
- `lock_test.png`：仅 hook SystemUI 门禁时内屏锁屏仍纯黑（display OFF）。
- 智能显示模式受"注视检测"门控（设备平放桌面时不点亮属预期），需手持朝向面部确认。
