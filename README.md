# hyperADB

给小米澎湃OS 4 平板用的一键配置小工具，界面基于 **Miuix**（Compose），视觉参考 KernelSU / LSPosed。

## 功能

- **多分屏**：写入 `persist.sys.multiple.split.*`，解锁最多 6 窗口分屏
- **高级材质**：写入柔光玻璃 / 背景模糊相关属性
- **恢复**：一键还原上述改动
- **日志**：记录每条命令与输出
- **Root 管理器自动识别**：KernelSU / KernelSU-Next / SukiSU / Magisk / APatch
- 执行前检查 Root；成功后弹日志窗，可继续执行另一项或重启

## 适用环境

- 小米平板 7 Pro（`muyu` / 24091RPADC），HyperOS 4.x
- 已解 BL + KernelSU（其他 root 方案理论兼容，取决于 `su` 实现）
- 属性写入需要 root；重启后生效

## 构建

要求：

- JDK 21
- Gradle 9.9.2
- Android SDK Platform 37 + Build-Tools 36

```bash
export JAVA_HOME=/path/to/jdk-21
./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

依赖：Miuix `top.yukonga.miuix.kmp:miuix-ui-android:0.9.4`（含 preference / icons），Compose BOM。

## 使用

1. 安装 APK，首次打开在 KernelSU 中授予 Root；
2. 「执行」页点功能右侧的「执行」，或进入详情页按步骤执行；
3. 执行成功后弹出日志窗，可选择立即重启（需要重启才生效）。

## 恢复

「恢复」页一键还原：关闭自由窗口、清空多分屏属性、还原 CPU/GPU 设备等级、关闭背景模糊。

## 免责声明

- 本项目仅用于**自己拥有**的设备；
- 修改 persist 属性可能导致系统行为变化，**风险自负**；
- 不要用于绕过任何服务的安全检测；
- 不同机型/版本的属性名可能不同，请自行确认后再执行。

## 许可

MIT License，见 LICENSE。

## 致谢

- UI 库：[Miuix](https://github.com/compose-miuix-ui/miuix)
- 高级材质属性参考：酷安 @做梦书 的 `os4_background_blur` 模块
- 视觉参考：KernelSU、LSPosed
