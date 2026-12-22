# LazyNotes KMP 共享层

## Android 工具选择

- 共享层的编译、测试、Lint 和依赖分析在 `shared/` 下使用 `./gradlew`。
- 涉及 Android 设备、模拟器或其他 Android 工具操作时，读取并遵循 [Android 工具选择](../androidApp/AGENTS.md#android-工具选择)。
- 纯 KMP 通用逻辑或纯 iOS 任务无需调用 Android CLI。
