# LazyNotes v0.1 · 第四阶段 · 双端原生首页开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [第三阶段验收](../03-timeline-store/tasks.md)

**状态**　2026-12-20，项目负责人确认 Android 和 iOS 首页功能验收完成。版本标签为 `v0.1.0`。

## 一、Android 首页（`androidApp/`）

- [x] **UI01 配置 Lifecycle 依赖与深浅色主题（无前置）**　在 `androidApp` 添加 `lifecycle-runtime-compose` 与 `lifecycle-viewmodel-ktx`（均为 2.11.1，通过 `ViewModelProvider` 获取实例）；实现 `TimelineTheme.kt`，对齐浅色/深色配色 token。
- [x] **UI02 实现 TimelineViewModel 与 TimelineRoute（UI01）**　持有 `createTimelineStore(application, viewModelScope, replaceDraft)`，`onCleared()` 调用 `close()`；使用 `collectAsStateWithLifecycle()` 收集 `store.state`；接入 `ON_RESUME` 与时区变化广播（Android 13+ 使用 `RECEIVER_NOT_EXPORTED`）刷新 `refreshTime()`；接入剪贴板与错误提示。
- [x] **UI03 实现时间线列表、空态/失败态与输入栏（UI02）**　实现居中标题「懒人笔记」、加载态、读取失败重试态、空态、右侧绿色气泡与方形默认头像、居中时间头、`scrollTargetId` 滚动定位与 `acknowledgeScroll` 回执、多行 `BasicTextField`（保留 IME 选区/组合态、无草稿持久化）及编辑底栏条。
- [x] **UI04 实现长按菜单、全文复制与确认弹窗（UI03）**　长按弹深灰悬浮菜单（「复制」「编辑」「删除」）；实现放弃草稿确认与永久删除确认弹窗；切换 `MainActivity` 入口并在 `TimelineScreen.kt` 中补充整页预览（已引入 `ui-tooling-preview` / `ui-tooling` 与共享 `TimelinePreviewFixtures`，覆盖浅/深色空态、多条、编辑态、读取失败、删除确认）。

## 二、iOS 首页（`iosApp/`）

- [x] **UI05 实现深浅色主题与 TimelineViewModel（无前置）**　实现 `TimelineTheme.swift`；实现 `@MainActor` `TimelineViewModel`（`@Observable`），使用 `store.state.value` 与 `Task` + `store.state.asAsyncSequence()` 订阅，幂等启停并在释放时取消 `Task` 及在主线程关闭 `store`（兼容 iOS 18.0）。
- [x] **UI06 实现时间线视图、输入栏与生命周期刷新（UI05）**　实现 `TimelineRoute` 与 `TimelineComposer`（按稳定 `row.id` 标识、居中标题、加载/失败/空态、滚动定位与回执、多行 `TextEditor` 与末尾换行自适应高度、编辑底栏条）；接入 `scenePhase` 与 `NSSystemTimeZoneDidChange` 调用 `refreshTime()`。
- [x] **UI07 实现长按菜单、全文复制与确认弹窗（UI06）**　实现深灰悬浮菜单（「复制」「编辑」「删除」）、放弃草稿与删除确认 Alert、Toast 错误提示；拆分纯展示 `TimelineScreen` 并补充 `Features/Timeline/` 下的整页与组件 `#Preview`（复用 `TimelinePreviewFixtures`，不打开真实数据库）；登记 `project.pbxproj` 并切换 `LazyNotesApp.swift` 根视图（保留 `-checkTimelineStore`）。

## 三、双端验收与归档

- [x] **UI08 Android 首页**　项目负责人确认 T01–T06 功能验收完成。
- [x] **UI09 iOS 首页**　项目负责人确认 T01–T06 功能验收完成。
- [x] **UI10 版本归档**　汇总双端验收结论、自动化检查和设备覆盖记录。Room schema 保持 v1。

### 功能验收范围

| 场景 | 验收要点 |
| --- | --- |
| 首页与输入 | 游客首页、空态与深浅色主题。中文输入、连续发送时保持键盘和光标行为 |
| 新建与重试 | 发送后立即清空输入框，失败气泡可重试且不覆盖下一条输入 |
| 列表与长按 | 新增长笔记滚到行尾，长按支持全文复制、编辑和删除，滚动收起菜单 |
| 编辑与删除 | 原位编辑后顺序不变，取消删除保留原文，确认删除后重启不再出现 |
| 离线与重启 | 离线写入的笔记重启后可读，未发送的草稿不恢复 |

### 2026-12-20 归档检查

- 使用本地 Kotlin 编译器和 JUnit 执行共享层 JVM 测试，30 项通过，包括时区变化时重置午夜任务和时间回拨时重新分组。
- `python3 docs/architecture/test_schema.py` 的 5 项设计 SQL 测试通过。真实 Room 文件测试见[第三阶段 TL17](../03-timeline-store/tasks.md)。
- 优化前的设备记录包括 Android 14（API 34）真机启动与浅深色检查、iOS 27.0 模拟器和 iOS 18.1.1 真机的 `TS13 Swift Export OK`。
- 最终功能结论来自项目负责人。本次归档未重跑双端设备测试，未收到最终设备清单、截图、API 26 专项结果、Compose 预览渲染结果或万条数据下的实机性能记录。
