# iOS 客户端

最低 iOS 18.0，Swift 6。使用 Kotlin 2.5.0 Swift Export（Beta）直接集成 Xcode。打开 LazyNotes.xcodeproj，选择 LazyNotes scheme 与 arm64 模拟器。真机运行另需选择自己的开发团队。

## 源码联调

Xcode 在编译 Swift 前执行 [build-shared.sh](build-shared.sh)。脚本从 ../shared 调用 `:shared:embedSwiftExportForXcode`，由 Kotlin Gradle 插件使用 Xcode 环境生成 Swift 模块与静态库并自动链接。请通过 Xcode 或 xcodebuild 构建，普通终端中单独调用 Gradle 时可能没有该任务。

模块名保持为 LazyNotesShared。rootPackage 折叠 com.lazynotes.shared 前缀，Swift 入口继续使用 `TimelinePreview.shared.snapshot()`。目前只展示虚构数据，未接入持久化。

在 iosApp/ 目录执行以下命令。需完整 Xcode、Gradle 所需的 JDK 25 和 Android SDK。首次迁移若索引仍指向旧框架，使用 Product → Clean Build Folder 后重建。

```sh
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
```

验收时检查生成的 Swift 模块、静态库以及模拟器中显示的样例 ID。旧版预编译 Objective-C Framework 无法验证此链路。

[官方配置](https://kotlinlang.org/docs/native-swift-export-setup.html) · [迁移说明](https://kotlinlang.org/docs/native-swift-export-migration-guide.html)
