# iOS 客户端

版本 `0.3.0`（Build `3`），最低 iOS 16.0，Swift 6。使用 Kotlin 2.4.21 和 SKIE 0.10.17 构建静态框架。打开 `LazyNotes.xcodeproj`，选择 `LazyNotes` scheme 与 arm64 模拟器；真机运行另需选择自己的开发团队。

> [v0.3 迁移计划](../docs/architecture/v0.3-toolchain.md)中的 iOS 16 兼容（05.C）和 iOS 独立构建（05.2）均已处理。新框架的链接与设备结果见[验收清单](../docs/specs/v0.3/05-release/tasks.md)。

## 架构与源码联调

- Xcode 在编译 Swift 前执行 [build-shared.sh](build-shared.sh)。脚本从 `../shared` 调用 `:shared:embedAndSignAppleFrameworkForXcode`，由 Kotlin Gradle 插件按 SDK 和配置生成 `LazyNotesShared.framework`。搜索路径和链接参数在 [LazyNotes.xcconfig](LazyNotes.xcconfig) 中配置。请通过 Xcode 或 `xcodebuild` 构建，普通终端中单独调用 Gradle 时可能没有该任务。
- 模块名保持为 `LazyNotesShared`，Swift 直接引用共享类型，无需 Kotlin 包名前缀。每个窗口由 `AppNavigation` 持有导航路径与 `NavigationResultBus`，通过 `NavigationStack` 组织 `TimelineRoute`、`ProfileRoute`、`SettingsRoute`、`TagManagementRoute` 与 `SearchRoute`。搜索选中笔记后投递 `SelectedNoteResult` 并退回根页，由 `TimelineRoute` 在重新显示时一次性消费并定位。各页面在首次显示时通过 `@StateObject` 创建 `ObservableObject` 模型，通过 SwiftUI `.task` 随页面显隐自动启停 `StateFlow` 观察，释放时关闭 Store。
- 预览均复用共享层纯内存 Fixtures（`TimelinePreviewFixtures`、`TagPreviewFixtures`、`SearchPreviewFixtures`），不打开真实数据库。

在 `iosApp/` 目录执行以下命令构建模拟器 Debug 包（需完整 Xcode、JDK 25 和 Android SDK）：

```sh
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
```

从 Swift Export 切换到 SKIE 后，如果能导入 `LazyNotesShared`，但编译报 `cannot find type`（如 `SessionNavigationState`、`AuthStore`），请在 Xcode 执行 Product → Clean Build Folder（⇧⌘K）后重新构建。真机和模拟器分别使用 `Debug-iphoneos` 和 `Debug-iphonesimulator`，旧产物目录下同名的 `LazyNotesShared.swiftmodule` 会遮蔽新框架。无需卸载手机上的应用。

如需验证草稿刷新隔离与 SKIE 订阅链路，可在 Debug 启动参数中传入 `-checkTimelineStore`，确认日志输出 `TS13 SKIE OK`、`ST08 SKIE OK` 和 `AT01 SKIE OK`。每项自检限时 10 秒，订阅提前结束或等待超时会报告失败。TS13 使用页面的 `observe()` 验证取消与恢复。

[SKIE 安装说明](https://skie.touchlab.co/Installation) · [Flow 订阅](https://skie.touchlab.co/features/flows)

## 本地 SwiftPM 实验

在仓库根目录运行 `bash shared/tools/swift-package.sh`，脚本从同一版本的源码构建真机和模拟器 arm64 Debug 框架，并打包为本地 XCFramework。使用相同的 Xcode 工具链，最低 iOS 16.0。

1. 将 `shared/shared/build/LazyNotesShared` 整个复制到独立客户端旁。再次生成前移走原包。
2. 在客户端副本中移除 Build LazyNotesShared 脚本阶段及 xcconfig 中对应的框架搜索路径和链接参数。保留应用图片与 Nuke 依赖。
3. 用 Add Local Package 导入该目录，添加 `LazyNotesSharedLibrary` 产品。代码继续 `import LazyNotesShared`。使用新的 DerivedData 验证，避免同时链接源码框架与包。
4. 以 `-checkTimelineStore` 启动，检查三条成功标记。回切源码时使用原工程与脚本。
