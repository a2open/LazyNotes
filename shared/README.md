# LazyNotesShared（标准 KMP 工程）

用于构建 **Android** 和 **iOS** 的共享业务逻辑与本地数据层（Gradle 9.7.0、AGP 9.3.1、Kotlin 2.4.21、SKIE 0.10.17、Room 3.0.2）。

- 真实源码位于 [shared/shared/src/](shared/README.md)。
- **Android** 通过组合构建（`includeBuild("../shared")`）直接消费源码，最低 API 26（共享层 compileSdk 37.0）。
- **iOS** 通过 Xcode 构建脚本调用 `:shared:embedAndSignAppleFrameworkForXcode`，由 SKIE 导出静态框架 `LazyNotesShared`，最低系统 iOS 16.0。
- **鸿蒙** 共用同一份源码，但使用独立的 Gradle 入口 [ohosShared](../ohosShared/README.md) 加载 CPF 工具链与 AKInterop。详见 [Gradle 工程结构与鸿蒙接入流程](../docs/architecture/gradle-ohos.md)。

[公开 API 手册](API.md) · [内部数据流与架构](shared/README.md) · [变更记录](CHANGELOG.md)

## 代码格式

Android 应用、标准 KMP 与鸿蒙共享工程共用根目录 [.editorconfig](../.editorconfig)（4 空格缩进、100 字符行宽）。Unicode 17 扩展字素簇属性表由 [graphemes.mjs](tools/graphemes.mjs) 生成，保留每行 10 个区间的格式。

## 构建与测试

在 `shared/` 目录下使用 JDK 25 与完整 Xcode 运行：

```sh
./gradlew :shared:check
./gradlew :shared:compileKotlinIosSimulatorArm64 :shared:compileKotlinIosArm64
```

### 运行 iOS 模拟器测试（Keychain 权限）

`IosSessionVaultTest` 需要真实运行中的模拟器钥匙串服务（默认独立模式会返回 `-25291`）。先确认已启动的 iPhone 模拟器 UDID，再传入 `-PiosTestDevice`：

```sh
xcrun simctl list devices booted
./gradlew :shared:iosSimulatorArm64Test -PiosTestDevice=<UDID>
```

## Store 生命周期与订阅契约

共享层通过只读 `StateFlow` Store 向上发布业务状态（[完整接口列表](API.md)）：

- **进程级**：`AccountStore` 在应用启动时创建一次，管理会话恢复、游客合并检查与后台同步调度。
- **页面级**：`TimelineStore`、`NoteTagEditorStore`、`TagManagementStore`、`SearchStore`、`AuthStore`、`ProfileStore`、`ChangePasswordStore` 均为页面/弹窗独占，在主线程创建与调用，退出时必须调用 `close()`。
- **收集与退订**：调用 `store.close()` 只会停止后续状态发布，**不会**主动结束 `StateFlow`。Android 通过生命周期收集自动取消；iOS 通过 SwiftUI `.task` 取消收集 `Task`；鸿蒙通过 `FlowSubscription.cancel()` 在页面隐藏时退订。
- **时间线**　恢复前台或系统时区变化时调用 `refreshTime()`。列表完成滚动定位后将 `scrollRequest.id` 传给 `acknowledgeScroll(id)`。
- **搜索页**　按读取到的笔记创建时间显示结果，不监听时区变化。恢复前台时调用 `refreshTime()` 校准日期筛选，跨午夜由 `SearchStore` 自动更新筛选范围。
