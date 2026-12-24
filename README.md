# 内屏全屏 AOD（Xiaomi 18 Fold / LSPosed 模块）

通过 LSPosed（libxposed API 102 现代模块）为小米18 Fold（lhasa / 2608BPX34C，HyperOS 4 / Android 17）
开启**内屏全屏 AOD** 支持：展开状态下无论"始终显示"还是"智能显示"模式，内屏均可显示 AOD。

## 根因

`/product/etc/device_features/lhasa.xml` 中：

```xml
<bool name="support_aod_fullscreen">true</bool>
<bool name="inner_screen_support_aod_fullscreen">false</bool>   <!-- 内屏被门禁 -->
```

`com.miui.utils.configs.MiuiConfigs` 的 `<clinit>` 将二者读入静态常量，
SystemUI 的 `com.android.keyguard.injector.DozeServiceHostInjector#isCurrentScreenFullAodEnabled()` 据此门禁：

```java
if (!mFullAodEnable) return false;
if (isFoldLargeScreenAndNotPad(ctx) && !MiuiConfigs.INNER_SCREEN_SUPPORT_FULL_AOD) return false;  // 内屏命中
return true;
```

消费该方法的调用链（静态分析自 classes.dex）：
`KeyguardPanelViewController.updateVisibility / wakeObserver / resetFullAodAniState`、
`MiuiFullAodManager$1.onDozingChanged`、`AnimationHelper`（时钟动画）、
`DisplayStateShaderController.needScreenOnAnimation`、`MiuiKeyguardWallPaperManager.needDelaySetWallPaper` 等。
`MiuiFullAodManager.fullAodEnable()` 链（`supportFullAod()`、`full_screen_aod_support`、`doze_always_on`）
**不含**内屏门禁，因此唯一门禁点即上述方法 —— hook 它返回 `true` 即充分。

## 实现

- 模块包名 `com.redstar.xiaomi.fold.allaod`，UI 使用 **Miuix（MIUIx Compose 组件库）**（Scaffold/TopAppBar/SwitchPreference/Card）。
- Hook：`hook(DozeServiceHostInjector#isCurrentScreenFullAodEnabled)`，`intercept` 中当开关启用时直接返回 `true`。
- 模块元数据：`META-INF/xposed/module.prop`（`minApiVersion=102`、`targetApiVersion=102`、`staticScope=true`）、
  `java_init.list`、`scope.list`（`com.android.systemui`）；API 依赖 `io.github.libxposed:api` 为 **compileOnly**
  （LSPosed 2.2.3 要求 API 类不得编译进模块 APK），`io.github.libxposed:service` 打包进 APK。
- 状态传递：SystemUI 内调用 `Settings.*` 会被平台以 attribution（"android"）拒绝，
  故模块自带 `ModuleContentProvider`（无调用方校验）在 UI 与 SystemUI 之间传递开关/注入状态；
  hook 内另带 3s TTL 轮询兜底与广播刷新接收器。
- 上下文：`onPackageLoaded` 处于 classloader 创建期，binder 调用的 attribution 异常且
  `createPackageContext` 会重入 `onPackageLoaded`；故上下文解析推迟到主线程 Handler
  （`currentApplication` 已就绪，attribution 正确）。

## 部署与验证

用 `adb devices` 选择已授权的设备，设置 `TEST_SERIAL` 后运行 `scripts/deploy.sh "$TEST_SERIAL"`。公开脚本仅安装调试包，不读取或改写 LSPosed 配置库，不重启系统或框架。请在 LSPosed 管理器里选择作用域。

历史验证记录：
- `aod_after.png`：hook 生效后，展开内屏 Dozing 状态显示 AOD（时钟/通知/充电），始终显示模式。
- `base_aod4.png`：hook 前同状态内屏为纯黑（无 AOD）。
- 智能显示模式受"注视检测"门控（设备平放桌面时不点亮属预期），需手持朝向面部确认。
