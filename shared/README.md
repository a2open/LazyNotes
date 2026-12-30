# LazyNotesShared

[公开接口与复核步骤](API.md) · [版本变更](CHANGELOG.md) · [v0.2 验收归档](../docs/specs/v0.2/04-native-ui/tasks.md)

> [v0.3 发布前计划](../docs/architecture/v0.3-toolchain.md)已切换至 Kotlin 2.4.21。Android 和 iOS 的共享层使用[标准 KMP 目录](gradle/libs.versions.toml)。已启用 SKIE 0.10.17，最低系统为 iOS 16.0。

Android 通过组合构建引用本工程的 `:shared` 源码（最低 API 26），iOS 16.0 起通过 SKIE 导出 `LazyNotesShared` 模块。详见 [Android 构建说明](../androidApp/README.md#构建与检查)和 [iOS 源码联调](../iosApp/README.md#架构与源码联调)。

## Kotlin 格式

Android 应用、共享层和鸿蒙共享工程共用仓库根目录的 [.editorconfig](../.editorconfig)。在 Android Studio 中使用 Reformat Code，Kotlin 源码和 Gradle Kotlin 脚本均采用 4 空格缩进、100 字符行宽。Unicode 字素表由 [生成脚本](tools/graphemes.mjs)维护，保留每行 10 个区间的排列。

## 鸿蒙验证构建

[鸿蒙共享工程](../ohosShared/README.md)和标准工程复用同一份源码。详见[Gradle 工程结构与鸿蒙接入流程](../docs/architecture/gradle-ohos.md)。

日常开发直接构建[鸿蒙应用](../harmonyApp/README.md)。手动验证时设置 `DEVECO_SDK_HOME`，在仓库的 `ohosShared/` 目录执行 `./gradlew :shared:syncOhosDebug`。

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
