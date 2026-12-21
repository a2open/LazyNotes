# iOS 客户端

最低 iOS 18.0，Swift 6。使用 Kotlin 2.5.0 Swift Export（Beta）直接集成 Xcode。打开 LazyNotes.xcodeproj，选择 LazyNotes scheme 与 arm64 模拟器。真机运行另需选择自己的开发团队。

## 源码联调

Xcode 在编译 Swift 前执行 [build-shared.sh](build-shared.sh)。脚本从 ../shared 调用 `:shared:embedSwiftExportForXcode`，由 Kotlin Gradle 插件使用 Xcode 环境生成 Swift 模块与静态库并自动链接。请通过 Xcode 或 xcodebuild 构建，普通终端中单独调用 Gradle 时可能没有该任务。

模块名保持为 LazyNotesShared。rootPackage 折叠 com.lazynotes.shared 前缀，首页通过 `timeline.IosTimeline.shared.create(replaceDraft:)` 接入 Room。预览数据只用于界面预览和订阅验证。

在 iosApp/ 目录执行以下命令。需完整 Xcode、Gradle 所需的 JDK 25 和 Android SDK。首次迁移若索引仍指向旧框架，使用 Product → Clean Build Folder 后重建。

```sh
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGNING_ALLOWED=NO build
```

## v0.2 存储与订阅验证

在 Apple Silicon Mac 安装 iOS 18 或更新版本的 iPhone 模拟器后，从仓库根目录运行 `python3 iosApp/verify-ios.py`。脚本默认使用 Xcode.app 与 Android Studio 自带的 JBR，可通过 DEVELOPER_DIR 和 JAVA_HOME 覆盖。

脚本通过 Gradle 重新运行共享层模拟器测试，检查本轮 XML 报告是否包含仓储、标签、搜索及时间线用例，再构建 Debug 应用，在单独创建的临时模拟器上以 `-checkTimelineStore` 启动。只有同时收到 `TS13 Swift Export OK` 和 `ST08 Swift Export OK` 才通过订阅检查。完成后删除本次创建的模拟器。构建与订阅日志保存在 `iosApp/build/verify-*/`，测试报告位于 `shared/shared/build/test-results/iosSimulatorArm64Test/`。

[官方配置](https://kotlinlang.org/docs/native-swift-export-setup.html) · [迁移说明](https://kotlinlang.org/docs/native-swift-export-migration-guide.html)
