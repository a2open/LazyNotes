# iOS 客户端

版本 `0.3.0`（Build `3`），最低 iOS 18.0，Swift 6。使用 Kotlin 2.5.0 Swift Export（Beta）直接集成 Xcode。打开 `LazyNotes.xcodeproj`，选择 `LazyNotes` scheme 与 arm64 模拟器；真机运行另需选择自己的开发团队。

> [v0.3 迁移计划](../docs/architecture/v0.3-toolchain.md)将导出方式改为 SKIE，最低系统降至 16.0。本文命令对应迁移前的工程。新框架的链接与设备结果见[验收清单](../docs/specs/v0.3/05-release/tasks.md)。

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

## 本地 SwiftPM 实验

默认保留 Xcode 源码联调。下列实验只覆盖同一 Xcode 工具链、iOS 18 及以上、arm64 模拟器和真机的 Debug 包。生成包依赖 Kotlin 2.5 的中间目录和 Package.swift 格式，升级插件后需要重新验证。

1. 在本目录先构建上文的模拟器 Debug 包，再使用相同源码与环境构建真机包。
   ```sh
   xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
     -destination 'generic/platform=iOS' ARCHS=arm64 build
   bash ../shared/tools/swift-package.sh
   ```
2. 将 `../shared/shared/build/LazyNotesShared` 整个复制到独立工程旁。重新生成前移走上一次的包。包内包含 Swift 导出源码、桥接头文件、协程支持和 Kotlin 静态库的 XCFramework。应用图片及 Nuke 依赖仍留在应用侧。
3. 在客户端副本移除目标的 Build LazyNotesShared 脚本阶段。用 Add Local Package 导入该目录并添加 `LazyNotesSharedLibrary` 产品。使用新的 DerivedData 构建，代码继续 `import LazyNotesShared`，无需 Gradle、共享源码或另加合并库。
4. 用 `-checkTimelineStore` 启动，两端均应输出 TS13、ST08、AT01 成功标记。检查结束后手动结束调试进程。回切使用原工程和原脚本，勿同时链接两种产物。
