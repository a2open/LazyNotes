# LazyNotes Android

## Android 工具选择

- Android 开发与验证优先使用 `android-cli`，参数不确定时查看对应子命令的 `--help`。无法满足需求时再使用其他工具。
- 编译、测试、Lint 和依赖分析使用 `./gradlew`。

## Compose

- 开发、重构或审核生产代码中的 Compose UI 时，如当前环境已安装 `jetpack-compose-performance` 技能则优先使用，避免过度优化。仅涉及测试或构建配置时无需使用。
- 区分 `Route`、`Screen` 和 `Component` 的职责。
- 复杂 `LaunchedEffect` 等副作用逻辑独立封装。

## 公共 UI 目录分类（`com.lazynotes.android.ui`）

跨页面复用的 UI 能力按职责存放在对应子包，不再平铺在 `ui` 根目录：

- `ui/theme`：应用主题、配色 token 与通用预览画布（如 `TimelineTheme`）。
- `ui/component`：通用基础交互与展示组件（如 `PageTopBar`、`ActionRow`、`SelectableTagChip`、后续通用弹窗/按钮等）。
- `ui/layout`：通用页面与内容布局容器（如 `StateLayout` 及配套状态占位与横幅组件）。
- `ui/image`：应用图片与头像磁盘/内存缓存初始化及解析（如 `AppImageCache`）。
- `ui/icon`：通用自定义图标（如 `AppIcons`）。
- `ui/effect`：通用 Compose 副作用封装（如 `SystemBroadcastEffect`）。
- `ui/format`：展示层格式化工具（如 `NoteTimeFormatter`）。

## UI 预览

- 使用 Compose `@Preview`。修改 UI 后通过 Android Compose Preview 渲染并检查预览。
- 弹窗与弹层（`Dialog`、`AlertDialog`、`ModalBottomSheet` 等独立窗口组件）须将「纯展示卡片/内容组件」与「窗口宿主」拆分：
  - 生产代码只保留真实窗口宿主，不得使用 `LocalInspectionMode` 分支切换布局，也不得为预览额外包裹根容器。
  - 为纯展示卡片/内容组件编写独立 `@Preview`（覆盖浅色、深色及关键状态）；如需展示遮罩背景，仅写在 `@Preview` 内部，不侵入生产组件。
