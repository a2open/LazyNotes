# iOS 客户端

版本 `0.2.0`（Build `2`），最低 iOS 18.0，Swift 6。使用 Kotlin 2.5.0 Swift Export（Beta）直接集成 Xcode。打开 `LazyNotes.xcodeproj`，选择 `LazyNotes` scheme 与 arm64 模拟器；真机运行另需选择自己的开发团队。

## 架构与源码联调

- Xcode 在编译 Swift 前执行 [build-shared.sh](build-shared.sh)。脚本从 `../shared` 调用 `:shared:embedSwiftExportForXcode`，由 Kotlin Gradle 插件生成 `LazyNotesShared` Swift 模块与静态库并自动链接。请通过 Xcode 或 `xcodebuild` 构建，普通终端中单独调用 Gradle 时可能没有该任务。
- 模块名保持为 `LazyNotesShared`，`rootPackage` 折叠 `com.lazynotes.shared` 前缀。每个窗口由 `AppNavigation` 持有导航路径与 `NavigationResultBus`，通过 `NavigationStack` 组织 `TimelineRoute`、`ProfileRoute`、`SettingsRoute`、`TagManagementRoute` 与 `SearchRoute`。搜索选中笔记后投递 `SelectedNoteResult` 并退回根页，由 `TimelineRoute` 在重新显示时一次性消费并定位。各页面在首次显示时创建 `@Observable` 模型，通过 SwiftUI `.task` 随页面显隐自动启停 `StateFlow` 观察，释放时关闭 Store。
- 预览均复用共享层纯内存 Fixtures（`TimelinePreviewFixtures`、`TagPreviewFixtures`、`SearchPreviewFixtures`），不打开真实数据库。

在 `iosApp/` 目录执行以下命令构建模拟器 Debug 包（需完整 Xcode、JDK 25 和 Android SDK；首次迁移若索引仍指向旧框架，先执行 Product → Clean Build Folder）：

```sh
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
```

如需验证 Swift Export 订阅链路，可在 Debug 启动参数中传入 `-checkTimelineStore`，确认日志输出 `TS13 Swift Export OK` 与 `ST08 Swift Export OK`。

[官方配置](https://kotlinlang.org/docs/native-swift-export-setup.html) · [迁移说明](https://kotlinlang.org/docs/native-swift-export-migration-guide.html)
