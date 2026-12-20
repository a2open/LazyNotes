# LazyNotes v0.1 · 第四阶段 · 双端原生首页开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [第三阶段验收](../03-timeline-store/tasks.md)

**状态**　UI01–UI07 双端代码已落地。UI08、UI09 的设备验证记录对应优化前版本，优化后检查见下文；T02–T06 完整交互回归（输入/长按菜单/全文复制/编辑/删除/重启无草稿）待人工真机点按确认。不改动 Room schema v1，不展示 v0.2+ 入口。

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

- [ ] **UI08 Android 编译、预览与真机 T01–T06 验收（UI04）**　`:app:assembleDebug`（含 `ui-tooling-preview` / `ui-tooling` 与 8 个 `@Preview`）通过（37s）；已在真机 `M2102K1C`（`ae5113cb`，Android 14 / API 34）安装启动并截图确认 T01 空态与浅色/深色主题正常、无未实现入口。因 Android Compose Preview sidecar 未启动，待打开面板渲染检查预览；因小米设备拦截 `adb shell input`（`INJECT_EVENTS`），T02–T06 交互及 API 26 待验证。
- [ ] **UI09 iOS 编译与模拟器/真机 T01–T06 验收（UI07）**　`xcodebuild`（iOS Simulator arm64 与真机 iOS 18.1.1 arm64）均构建成功且业务 Swift 文件零警告；`-checkTimelineStore` 在 `iPhone 17` 模拟器（iOS 27.0）与 `Android的iPhone`（`iPhone12,3`，iOS 18.1.1）均输出 `TS13 Swift Export OK`；模拟器空态与浅/深色截图正常。T02–T06 交互（输入/IME、长按菜单、全文复制、编辑、删除、杀进程无草稿）待人工点按验收。
- [ ] **UI10 验收归档与未覆盖项记录（UI08、UI09）**　已确认 `shared/shared/schemas` 无变化。待 UI08、UI09 交互回归完成后补充最终截图与结论（仍未覆盖 Android API 26）。

### 审核后回归

- 共享层通过本地 Kotlin 编译器和 JUnit 运行 23 项测试，覆盖万条数据下输入复用列表、编辑加载与清空。Room schema 无改动。
- Android 使用本地缓存依赖与 Compose 编译器检查页面和预览源码。Gradle 受沙箱套接字限制，需重新构建 APK 并渲染预览。
- iOS 已编译 arm64 KLIB 并生成 Swift 接口。沙箱阻止 Swift 宏插件运行，临时副本使用 SwiftUI.State 类型别名并转换预览声明做 Swift 6 类型检查，仍需 Xcode 完整构建。
- [ ] 双端快速输入 A → AB → A、拼音选词、中间插入和删除，核对光标及保存结果。新建立即清空，失败时保留气泡并验证重试不影响下一条输入。取消编辑或编辑成功应清空，编辑失败应保留内容。
- [ ] Android 发送超过两屏的长笔记，确认行尾可见，后续输入不会再次触发滚动。
- [ ] iOS 长按后直接拖动应收起菜单并滚动。万条数据连续输入时确认行缓存未重建。
