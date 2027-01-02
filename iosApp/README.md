# iOS 客户端

版本 `0.3.0`（Build `3`），最低支持 **iOS 16.0**，Swift 6。采用 Kotlin 2.4.21 与 SKIE 0.10.17 导出静态框架 `LazyNotesShared`。用 Xcode 打开 `LazyNotes.xcodeproj` 选择 `LazyNotes` scheme 与 arm64 模拟器即可运行；真机运行需选择个人开发团队。

## 架构与源码联调

- **Xcode 集成**：编译 Swift 前自动运行 [build-shared.sh](build-shared.sh)，在 `../shared` 下执行 `:shared:embedAndSignAppleFrameworkForXcode` 按当前 SDK 与构建配置生成 `LazyNotesShared.framework`；链接参数配置在 [LazyNotes.xcconfig](LazyNotes.xcconfig)。
- **导航与状态管理**：Swift 直接 `import LazyNotesShared`（无包名前缀）。[AppNavigation](LazyNotes/Navigation/AppNavigation.swift) 为每个窗口创建独立的 [AppNavigator](LazyNotes/Navigation/AppNavigator.swift)，通过 `NavigationStack` 组织 `Timeline`、`Profile`、`Settings`、`Auth`、`Tags` 与 `Search`；兼容 iOS 16.0，页面模型遵循 `ObservableObject`，由 [ViewModelHost](LazyNotes/Core/State/ViewModelHost.swift) 通过 `@StateObject` 持有并随 `.task` 自动启停 `for await` 状态订阅，销毁时调用 `store.close()`。
- **预览**：全部 `#Preview` 均复用共享层纯内存 Fixtures（`TimelinePreviewFixtures`、`TagPreviewFixtures`、`SearchPreviewFixtures` 等），不打开真实数据库。

## 导航检查点

[AppCheckpoints](LazyNotes/Navigation/AppDestination.swift) 用静态常量声明检查点和返回值类型。接收页面在稳定的页面根视图上挂载 [navigationCheckpoint](LazyNotes/Navigation/NavigationCheckpointModifier.swift)，同一个检查点在每层只挂一次。搜索页通过环境中的 `AppNavigator` 返回选中的笔记。

```swift
// TimelineRoute
.navigationCheckpoint(AppCheckpoints.timeline) { result in
    model.locateNote(id: result.noteId)
}

// SearchRoute
navigator.returnToCheckpoint(AppCheckpoints.timeline, value: SelectedNoteResult(noteId: noteId))
```

检查点仅在当前 `NavigationStack` 中生效。从不同入口进入搜索页都可退到最近一层已登记的目标。目标页显示时取走一次结果，普通返回不触发回调。找不到目标时返回 `false`，路径保持不变。出栈或替换页面会移除对应检查点及待处理结果。

在 `iosApp` 下运行 `./Tests/check.sh` 可验证导航检查点和笔记时间的时区、跨年边界，无需启动模拟器或访问数据库。仅验证导航时可运行 `./Tests/check-navigation.sh`。

## 代码格式

使用 Xcode 自带 `swift-format`（配置见 [.swift-format](.swift-format)，4 空格缩进、100 字符行宽）：

```sh
cd iosApp
xcrun swift-format lint --strict --recursive LazyNotes
xcrun swift-format format --in-place --recursive LazyNotes
```

若命令行工具指向 Command Line Tools，先执行 `export DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer`。

## 命令行构建与自检

需完整 Xcode、JDK 25 与 Android SDK（用于 Gradle 解析共享工程）：

```sh
cd iosApp
xcodebuild -project LazyNotes.xcodeproj -scheme LazyNotes -configuration Debug \
  -destination 'generic/platform=iOS Simulator' ARCHS=arm64 CODE_SIGN_ALLOWED=NO build
```

> [!TIP]
> 若能 `import LazyNotesShared` 但报 `cannot find type`，在 Xcode 中执行 **Product → Clean Build Folder（`⇧⌘K`）** 清理旧框架缓存后重建即可。

- **订阅链路自检**：在 Debug Scheme 启动参数传入 `-checkTimelineStore`，确认日志输出 `TS13 SKIE OK`、`ST08 SKIE OK` 和 `AT01 SKIE OK`（[TimelineSubscriptionCheck.swift](LazyNotes/Debug/TimelineSubscriptionCheck.swift)）。
