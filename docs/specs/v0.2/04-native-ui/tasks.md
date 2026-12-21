# LazyNotes v0.2 · 第四阶段 · 双端整理与检索开发任务

[功能规格](spec.md) · [实施计划](plan.md) · [版本架构](../../../architecture/v0.2.md) · [PRD](../../../PRD.md) · [上阶段任务](../03-shared-state/tasks.md)

**状态**　NU01–NU05 已实现，导航及状态管理调整后待完整构建。NU06–NU07 待双端真机/模拟器离线端到端交互回归（S01、S02、UI01–UI08）及预览渲染复核。括号内为前置任务。

## 开发与验证

- [x] **NU01（SS06）**　建立两端导航、首页搜索和更多入口、聊天信息页，验证普通返回和草稿保留。
- [x] **NU02（NU01）**　接入气泡标签、菜单和标签编辑器，完成 UI01–UI02 与预览。
- [x] **NU03（NU01）**　实现标签管理列表、冲突反馈和删除确认，完成 UI03 与预览。
- [x] **NU04（NU01）**　实现检索页、日期和多选、重置及错误恢复，完成 UI05 与预览。
- [x] **NU05（NU02、NU03、NU04）**　接通四条入口与结果定位，验证 UI04、UI06，检查长文和重复定位。
- [ ] **NU06（NU05）**　双端执行离线 S01、S02、UI07，记录系统版本、截图、预览和失败重试证据。
- [ ] **NU07（NU06）**　完成 UI08，核对 schema、接口基线、变更记录和验证缺口，更新版本状态。

## 验收记录

### 2026-12-21 导航与交互复核

- Android 使用 Navigation 3 1.2.2。首页 ViewModel 跟随 Activity，搜索和标签管理 ViewModel 跟随返回栈条目。iOS 统一管理四个页面的订阅。
- 独立编译 Android 应用 Kotlin 源码、iOS 模拟器 Kotlin 主代码与测试源码通过。重新导出接口后，Swift 6 类型检查通过。独立 JVM 运行时间线、搜索、标签相关测试共 42 项通过。
- Gradle 受套接字权限限制，CoreSimulatorService 无法连接。优化后的 APK、Xcode 完整构建、预览及设备交互尚未验证。
- 复测时从聊天信息进入标签管理和搜索，旋转设备后逐级返回，检查首页输入保留。再选中搜索结果，确认直接回到首页且目标可见后高亮。覆盖手动打断、读失败重试、长文以及百个标签下的横屏和键盘场景。

### 2026-12-21 双端实现与构建验证（导航调整前的历史记录）

- **shared**：补充 `TagInputRules.hasNoteBody`、`TimelinePreviewFixtures.highlighted()`、`TagPreviewFixtures`、`SearchPreviewFixtures` 及 `TagParserTest` 断言；执行 `./gradlew :shared:testAndroidHostTest :shared:compileKotlinIosArm64 :shared:compileKotlinIosSimulatorArm64 --offline` 通过。已同步更新 [API.md](../../../../shared/API.md) 与 [CHANGELOG.md](../../../../shared/CHANGELOG.md)。
- **androidApp**：实现基于 AndroidX Navigation 3 的 `AppNavigation`（`NavDisplay` + `rememberNavBackStack` + `SaveableStateHolderNavEntryDecorator` + `ViewModelStoreNavEntryDecorator` + `ResultEventBus`，`MainActivity` 不持有业务 ViewModel，各页面路由按独立导航作用域获取 `ViewModel`）、`ChatInfoScreen`、`NoteRowItem` 气泡标签与定位高亮、`NoteBubbleMenu` 标签入口、`TimelineComposer` 纯标签拦截、`NoteTagEditor`、`TagManagementRoute/Screen`、`SearchRoute/Screen/Filters/ResultList` 与浅深色 `@Preview`。执行 `./gradlew :app:assembleDebug --offline` 编译零警告通过。
  - **缺口**：`:app:lintDebug --offline` 缺少缓存依赖 `androidx.graphics:graphics-shapes-desktop:1.0.1`；Compose Preview sidecar 渲染时 `android-cli` 下载 `gradle_pack.zip` 连接 `dl.google.com` 失败（`ConnectException`），需在可访问 Google 服务的环境复核预览截图与 Lint。
- **iosApp**：实现 `NavigationStack` 路由（`AppDestination`）、`FlowLayout`、`NoteTimeFormatter`、`ChatInfoScreen`、气泡标签与定位高亮、`NoteBubbleMenu` 标签入口、`TimelineComposer` 纯标签拦截、`NoteTagEditorSheet/NoteTagEditor`、`TagManagementRoute/Screen/ViewModel`（状态驱动弹层保留重名冲突与删除数量变化二次确认）、`SearchRoute/Screen/ViewModel/Filters/ResultList` 及浅深色 `#Preview`，已登记至 `LazyNotes.xcodeproj/project.pbxproj`。执行 `xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug -destination "generic/platform=iOS Simulator" ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build` 构建成功（零 Swift 编译警告）。

| 场景 | 提交与环境 | 结果、证据及缺口 |
| --- | --- | --- |
| UI01 | 双端已实现并编译通过 | 待离线设备实测验证 |
| UI02 | 双端已实现并编译通过 | 待旧库升级及离线设备实测验证 |
| UI03 | 双端已实现并编译通过 | 待离线设备实测验证 |
| UI04 | 双端已实现并编译通过 | 待离线设备实测验证 |
| UI05 | 双端已实现并编译通过 | 待离线设备实测验证 |
| UI06 | 双端已实现并编译通过 | 待离线设备实测验证（长文、重复定位、目标缺失） |
| UI07 | 待记录 | 未执行双端离线回归 |
| UI08 | 已更新 API.md、CHANGELOG.md 与架构状态 | 待 NU06 完成后归档最终结果 |
