# hyperADB

给小米澎湃OS（HyperOS）手机 / 平板用的系统属性配置工具，界面基于 **Miuix**（Jetpack Compose），视觉参考 KernelSU / LSPosed。

## 功能（2.0.0）

- **通用机型适配**：不再只针对某一块平板，手机和平板都能用
  - 平板模式：多分屏 + 高级材质（平板参数）
  - 手机模式：自动隐藏多分屏，高级材质只写模糊开关，不写平板专有参数（防污染）
- **Root 门控**：启动即检测 Root，未授权时提示「无 Root 权限」，命令不会执行
- **快照与恢复**：执行修改前自动快照当前属性；恢复时按快照写回，快照为空则清空属性。手机端只快照/恢复模糊开关，不写平板与性能等级参数
- **重启确认**：修改/恢复完成后提示重启设备生效，绝不自动重启
- **执行日志**：每条命令与输出都会记录，可一键导出到 `Download/hyperadb-log-*.txt`
- **自动执行**：自动判断设备类型——平板执行「多分屏 + 高级材质」，手机只执行「高级材质」
- **自定义等级**：手动输入 CPU / GPU 等级（1-6，6 = ULTRA_DEVICE）
- **响应式布局**：手机小屏自动收紧边距，卡片不再被裁切
- **液态玻璃导航**（[Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)）：平板左侧竖排玻璃栏，手机底部 iOS 风格玻璃栏，支持模糊 / 折射 / 高光

## 适用环境

- 小米 / 红米，HyperOS 2 / 3 / 4（属性名以系统实际为准）
- 已解锁 BL 并具备 Root（KernelSU / KernelSU Next / SukiSU / Magisk / APatch）
- 属性修改重启后生效

## 构建

要求：

- JDK 21
- Gradle 9.9.2
- Android SDK Platform **37.2**（minor SDK，AGP 9 需 `compileSdkMinor = 2`）
- Android SDK Platform 37 + Build-Tools 36

```bash
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

依赖：Miuix `top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`，Compose BOM 2026.12.00，`io.github.kyant0:backdrop:2.0.2`，`io.github.kyant0:shapes:1.2.1`。

## 使用

1. 安装 APK，打开后在 Root 管理器中授权；
2. 「执行」页右侧按钮直接执行，点整行可看每一步命令；
3. 执行成功弹出日志窗，会提示「成功，请重启设备生效」，可恢复或重启设备（需确认）；
4. 恢复页也支持手动保存快照；日志导出在「设置 → 日志」里。

## 免责声明

- 本项目仅用于**自己拥有**的设备；
- 修改系统属性有风险，请先备份、确认机型参数后再执行，**风险自负**；
- 不同机型 / 系统版本的属性名可能不同，不属于 bug；
- 请勿用于绕过任何服务的安全检测。

## 许可

MIT License，见 LICENSE。

## 致谢

- UI 库：[Miuix](https://github.com/compose-miuix-ui/miuix)
- 视觉参考：KernelSU、LSPosed

## 关于 ADB

本应用**不使用 ADB**，也不需要电脑或无线调试。

所有操作都通过 **Root 权限（su）** 执行 `setprop` 写系统属性，支持 KernelSU / KernelSU Next / SukiSU / Magisk / APatch。「ADB」只是名字里的历史叫法。