# LazyNotes

## Android 工具选择

适用于 `androidApp/` 和 `shared/` 中涉及 Android 的任务，包括从仓库根目录发起的 Android 验证。纯 iOS 或纯 KMP 通用逻辑任务无需调用 Android CLI。

- 需要安装或启动应用、管理模拟器、检查 UI 层级、截图、渲染 Compose 预览、分析 APK/AAB/AAR/JAR、管理 Android SDK 或查阅 Android 官方文档时，优先读取本地 `android-cli` 技能的 `SKILL.md`，使用其指导的 `android` 命令。命令参数不确定时查看对应子命令的 `--help`。
- 编译、测试、Lint 和依赖分析使用对应工程目录下的 `./gradlew`。例如，先在 `androidApp/` 构建 APK，再优先用 Android CLI 安装、启动和检查界面。

## 代码注释

注释统一使用中文，以方便代码审核快速理解意图为准：

- 公开 API（尤其是 `shared/` 跨平台接口）、关键状态字段及生命周期/线程契约，需写简短 KDoc。
- 状态流转、并发时序、复杂条件分支和隐含前置条件，需就地说明意图；编号或复杂测试补一句场景说明。
- 不复述字面逻辑；修改行为时同步更新注释。
