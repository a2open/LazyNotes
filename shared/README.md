# LazyNotesShared

[公开接口与复核步骤](API.md) · [版本变更](CHANGELOG.md) · [v0.2 验收归档](../docs/specs/v0.2/04-native-ui/tasks.md)

> [v0.3 发布前计划](../docs/architecture/v0.3-toolchain.md)已切换至 Kotlin 2.4.21。Android 与 shared 共同导入[仓库版本目录](../gradle/lazynotes.versions.toml)。已启用 SKIE 0.10.17，最低系统为 iOS 16.0。

当前目录是独立 Gradle 构建，版本 `0.3.0`。子目录 `shared/` 对应 `:shared` 库，Android 通过 `com.lazynotes:shared` 引用（最低 API 26），iOS 16.0 起通过 SKIE 导出 `LazyNotesShared` 模块。

## 本地分发

在本目录执行以下命令，将 KMP 根元数据和 Android AAR 一并发布到 `build/repository`。可用 `-PsharedRepo=/绝对路径` 指定其他本地目录。

```sh
./gradlew :shared:publishKotlinMultiplatformPublicationToLocalSdkRepository :shared:publishAndroidPublicationToLocalSdkRepository
```

Android 发布任务先发布根元数据，AAR 发布成功后才写入 `catalog/<sharedSdk>/lazynotes.versions.toml`，当前版本为 `catalog/0.3.0/lazynotes.versions.toml`。只发布根元数据不会生成快照。旧客户端首次迁移时请将 `-PversionCatalog` 改为带版本的路径。独立消费需保留整个 Maven 目录及 Gradle 模块元数据，并按 [Android 构建说明](../androidApp/README.md#构建与检查)指定该快照的绝对路径。iOS 实验包见 [SwiftPM 验证步骤](../iosApp/README.md#本地-swiftpm-实验)。产物包含构建时的环境 ID，勿将开发环境包作为公共发行物。

可在本目录运行 `python3 tools/test_sdk_catalog.py`，验证同一临时仓库中多版本共存、单独发布根元数据和 AAR 发布失败时的快照行为。

## 构建与测试

使用 JDK 25 与完整 Xcode，在本目录执行：

```sh
./gradlew :shared:check
./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64
```

iOS 钥匙串测试需要正在运行的模拟器。默认独立运行模式可能返回 `-25291`。先用 `xcrun simctl list devices booted` 确认已启动的 iPhone 模拟器，再执行 `./gradlew :shared:iosSimulatorArm64Test -PiosTestDevice=<UDID>`，将 `<UDID>` 换成设备标识。测试专用钥匙串权限只链接到模拟器测试程序。

上述任务验证共享层规则、状态机与本地存储测试及 iOS 目标编译；SKIE 由 [Xcode 构建](../iosApp/README.md) 触发。此前 v0.2.0 已在双端接入完整的时间线、标签编辑、标签管理与组合检索能力，详见 [v0.2 架构设计](../docs/architecture/v0.2.md)。

[从一条笔记读懂共享层](shared/README.md#从一条笔记读懂代码) · [空间隔离与同步队列数据流向](shared/README.md#空间隔离与同步队列数据流向) · [v0.1 架构设计](../docs/architecture/v0.1.md)

## 共享状态与订阅契约

共享层通过四个只读 `StateFlow` Store 向上提供业务状态，分别位于 `timeline`、`tags` 与 `search` 子包（Swift 直接使用不带包名前缀的类型）：

- **Android**：通过 `createTimelineStore`、`createNoteTagEditorStore`、`createTagManagementStore`、`createSearchStore` 在对应 `AndroidViewModel` 的 `viewModelScope` 中创建，UI 按生命周期收集 `store.state`，`onCleared()` 时调用 `store.close()`。
- **iOS**：通过 `IosTimeline.shared.create(account:replaceDraft:)`、`IosTags.shared.createEditor` / `createManagement`、`IosSearch.shared.create` 在 `@MainActor` 模型中创建，通过 `store.state.value` 读取初值并在 `Task` 中用 `for await` 观察 `store.state`。离开页面或退后台时取消 `Task`，释放时调用 `store.close()`（`StateFlow` 不会随 `close()` 自动结束）。
- **时间与定位**：前台跨午夜由 Store 定时刷新；恢复前台或系统时区变更时平台需调用 `refreshTime()`。目标行完成滚动定位后将 `scrollRequest.id` 回传给 `acknowledgeScroll(id)`。

[v0.2 共享状态验收](../docs/specs/v0.2/03-shared-state/tasks.md) · [v0.2 本地存储验收](../docs/specs/v0.2/02-local-storage/tasks.md)
