# LazyNotes KMP 共享层

## 构建与工具选择

- Android 和 iOS 共享层的编译、测试、Lint 和依赖分析在 `shared/` 下使用 `./gradlew`。
- 涉及 Android 设备、模拟器或其他 Android 工具操作时，读取并遵循 [Android 工具选择](../androidApp/AGENTS.md#android-工具选择)。
- 纯 KMP 通用逻辑、纯 iOS 或纯鸿蒙任务无需调用 Android CLI。
- 单独构建或测试鸿蒙目标时，按[鸿蒙工程说明](../harmonyApp/README.md)在 `ohosShared/` 下使用 `./gradlew`。
