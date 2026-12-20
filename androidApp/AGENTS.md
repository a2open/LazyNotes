# LazyNotes Android

## Android 工具选择

- 需要安装或启动应用、管理模拟器、检查 UI 层级、截图、渲染 Compose 预览、分析 APK/AAB/AAR/JAR、管理 Android SDK 或查阅 Android 官方文档时，优先读取本地 `android-cli` 技能的 `SKILL.md`，使用其指导的 `android` 命令。命令参数不确定时查看对应子命令的 `--help`。
- 编译、测试、Lint 和依赖分析使用对应工程目录下的 `./gradlew`。例如，先在 `androidApp/` 构建 APK，再优先用 Android CLI 安装、启动和检查界面。

## Compose

- 区分 `Route`、`Screen` 和 `Component` 的职责。
- 复杂 `LaunchedEffect` 等副作用逻辑独立封装。
- 优先向子组件传递必要的数据与事件，减少不必要的状态依赖。

## UI 预览

使用 Compose `@Preview`。修改 UI 后通过 Android Compose Preview 渲染并检查预览。

## 代码注释

公开 API、关键状态字段及生命周期和线程契约使用简短的 KDoc。
