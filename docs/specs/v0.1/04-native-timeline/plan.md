# LazyNotes v0.1 · 第四阶段 · 实施计划

**状态**　实现已落地，交互验收进行中。依据[第四阶段规格](spec.md)、[v0.1 架构](../../../architecture/v0.1.md)和[第三阶段验收](../03-timeline-store/tasks.md)。

## 1. 交付范围与文件规划

### Android（`androidApp/`）

1. **依赖更新**（[libs.versions.toml](../../../../androidApp/gradle/libs.versions.toml)、[app/build.gradle.kts](../../../../androidApp/app/build.gradle.kts)）
   - 新增 `androidx.lifecycle:lifecycle-runtime-compose` 与 `androidx.lifecycle:lifecycle-viewmodel-ktx`（用于 `ViewModel`、`viewModelScope`、`collectAsStateWithLifecycle`），版本为 2.11.1。预览使用 ui-tooling-preview，调试构建另引入 ui-tooling。
2. **主题与颜色**（`feature/timeline/TimelineTheme.kt`）
   - 定义与 `LazyNotes.html` 一致的浅色/深色配色 token（`LocalTimelineColors`），跟随 `isSystemInDarkTheme()`。
3. **状态持有层**（`feature/timeline/TimelineViewModel.kt`）
   - 继承 `AndroidViewModel`，创建 `createTimelineStore(application, viewModelScope, replaceDraft)`，公开 `state: StateFlow<TimelineState>` 及转发操作方法，`onCleared()` 调用 `store.close()`。
4. **首页路由与纯 UI**（`feature/timeline/TimelineRoute.kt`、`feature/timeline/TimelineScreen.kt`、`feature/timeline/TimelineActions.kt`、`feature/timeline/components/`）
   - `TimelineRoute`：收集 `store.state`（`collectAsStateWithLifecycle`），监听 `ON_RESUME` 与 `ACTION_TIMEZONE_CHANGED` 调用 `refreshTime()`，通过 `ClipboardManager` 复制正文，错误使用系统 Toast。仅 Android 13 以下额外显示「已复制」。
   - `TimelineScreen` 编排顶栏、刷新失败横幅、内容区、输入栏和弹窗。页面事件由 `TimelineRoute` 绑定到 `TimelineActions`。
   - `TimelineContent` 管理加载、空态、读失败、列表位置和当前菜单，`TimelineList` 按笔记 ID 展示行并处理滚动。输入栏、气泡、菜单和弹窗放在 `feature/timeline/components/`。
   - `NoteBubble` & 长按悬浮菜单：使用 `combinedClickable(onLongClick = ...)` 触发深灰色 `Popup` 悬浮菜单，含「复制 / 编辑 / 删除」。
   - 滚动定位：监听 `state.scrollTargetId`，当目标 ID 出现在 `rows` 中后先定位行，再按实际布局滚过超出视口的正文，确认行尾可见后回调 `acknowledgeScroll(id)`。
5. **入口切换**（[MainActivity.kt](../../../../androidApp/app/src/main/kotlin/com/lazynotes/android/MainActivity.kt)）
   - 从 `TimelineSample(TimelinePreview.snapshot())` 切换为 `TimelineRoute()`；保留 `enableEdgeToEdge()`。
   - 补充 `TimelineScreen` 的 `@Preview`（浅色/深色、空态/编辑态），便于用 `android preview render` 检查 UI。

### iOS（`iosApp/`）

1. **主题与颜色**（`LazyNotes/Features/Timeline/TimelineTheme.swift`）
   - 定义跟随 `@Environment(\.colorScheme)` 的颜色常量，与 Android 保持一致。
2. **状态持有层**（`LazyNotes/Features/Timeline/TimelineViewModel.swift`）
   - `@MainActor @Observable final class TimelineViewModel`
   - 持有 `TimelineDraft`，创建 `timeline.IosTimeline.shared.create(replaceDraft:)` 时弱引用草稿对象。
   - `private(set) var state: timeline.TimelineState`（用 `store.state.value` 初始化）
   - `startObserving()`：幂等启动（先取消旧 `Task`），在 `Task { [weak self] in for try await s in store.state.asAsyncSequence() { ... } }` 中更新 `self.state`。
   - `stopObserving()`：取消观察 `Task`。
   - `isolated deinit`：模型释放时在主执行器取消收集任务并关闭 Store。
   - 转发 `submit(text)`、`requestEdit(id, hasDraft)`、`cancelEdit`、`requestDelete`、`confirm`、`dismiss`、`retryRead`、`acknowledgeScroll`、`refreshTime`。
3. **首页视图组件**（`LazyNotes/Features/Timeline/TimelineRoute.swift`、`LazyNotes/Features/Timeline/TimelineActions.swift`、`LazyNotes/Features/Timeline/Components/`）
   - `TimelineRoute` 持有模型并绑定页面事件。`TimelineScreen` 编排顶栏、加载、重试、空态、列表和输入栏，协调焦点与菜单。
   - `TimelineList` 在 `LazyVStack` 上使用 `.scrollTargetLayout()`，由 `ScrollView` 绑定 `ScrollPosition`。查询包含目标 ID 后请求底部对齐，并回执该请求已发出。模型仅在 `sharesRowsWith(previous:)` 为假时重建行缓存。
   - `NoteRowItem` 和 `NoteBubbleMenu` 分别展示笔记与长按菜单。确认框使用 `TimelineConfirmationDialogModifier`，短提示通过 `Core/UI/ToastModifier.swift` 提供的 `.toast($toast)` 挂载。
   - `TimelineComposer`：多行 `TextEditor`（动态限高、回车换行、不持久化草稿）、编辑态条（「正在编辑」「取消」）、右侧主按钮（「发送」/「保存」）。
   - 前台与时区刷新：监听 `scenePhase == .active` 和 `NotificationCenter.default.publisher(for: NSSystemTimeZoneDidChange)` 调用 `model.refreshTime()`。
4. **Xcode 工程与入口**（[LazyNotesApp.swift](../../../../iosApp/LazyNotes/LazyNotesApp.swift)、[project.pbxproj](../../../../iosApp/LazyNotes.xcodeproj/project.pbxproj)）
   - 默认根视图切换为 `TimelineRoute()`；保留 `#if DEBUG` 的 `-checkTimelineStore` 启动参数，验证实现位于 `LazyNotes/Debug/TimelineSubscriptionCheck.swift`。
   - 新增 Swift 源文件同步登记到 `project.pbxproj`（确保 `xcodebuild` 与 Xcode 打开都能直接编译）。

## 2. 风险与关键细节

1. **Swift 6 并发与生命周期**：首次显示时创建模型，避免视图重建时重复创建 Store。离开页面暂停订阅，释放模型时在主执行器关闭 Store。
2. **Swift Export `rows` 迭代**：直接读取 Swift Export 导出的 `state.rows`，由模型缓存 `[timeline.NoteRow]`。列表通过 `ForEach(rows, id: \.id)` 使用笔记 ID 标识行。
3. **长按悬浮菜单定位与遮挡**：Bubble 靠屏幕顶部时菜单自动翻到气泡下方；点击菜单外空白区域或滚动时收起。
4. **输入法组合态**　双端通过 `TimelineActions` 转发事件。Android 由 ViewModel 持有 `TextFieldState`，iOS 由输入栏观察页面的 `TimelineDraft`。普通输入不经过 Store，载入原文或清空时由 Store 同步调用 `replaceDraft`。中文输入需在设备上验证。
5. **不持久化草稿**：Android 禁用 `SavedStateHandle` 与 `rememberSaveable`；iOS 禁用 `@SceneStorage` 与 `UserDefaults` 存储输入草稿。
6. **Toast / 错误提示语义**：`TimelineStore` 保留 `actionError` 直到下次操作或重试清除，UI 端用 `error` 变化（含触发序号或 `LaunchedEffect(state.error)`）弹一次 Toast，避免重组反复弹出。

## 3. 验证策略

1. **Android**：
   - `androidApp/` 执行 `./gradlew :app:assembleDebug`（及 `:app:lintDebug` 如适用）。
   - 用 `android preview render` 渲染关键 Compose 预览并肉眼检查浅/深色样式。
   - 在真机 `V2458A`（Android 17）安装运行，逐项验证 T01–T06、深浅色、软键盘、重开持久化与无草稿恢复；用 `android layout` / `android screen capture` 辅助验收。
2. **iOS**：
   - `xcodebuild`（iOS Simulator arm64）构建成功且无 Swift 6 警告。
   - 在 `iPhone 17` 模拟器（iOS 27.0）验证 `-checkTimelineStore` 仍输出 `TS13 Swift Export OK`。
   - 实际运行 `TimelineRoute`，逐项验证 T01–T06、深浅色、软键盘、重开持久化与无草稿恢复，并截图检查视觉效果。
3. **未变更保护**：
   - `shared/shared/schemas` 保持无改动；如有共享层微调（尽量不需要），复跑 `shared/` 回归测试。
