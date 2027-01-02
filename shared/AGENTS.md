# LazyNotes KMP 共享层

## 构建与工具选择

- Android 和 iOS 共享层的编译、测试、Lint 和依赖分析在 `shared/` 下使用 `./gradlew`。
- 涉及 Android 设备、模拟器或其他 Android 工具操作时，读取并遵循 [Android 工具选择](../androidApp/AGENTS.md#android-工具选择)。
- 纯 KMP 通用逻辑、纯 iOS 或纯鸿蒙任务无需调用 Android CLI。
- 单独构建或测试鸿蒙目标时，按[鸿蒙工程说明](../harmonyApp/README.md)在 `ohosShared/` 下使用 `./gradlew`。

## 鸿蒙导出注解

- 导出给鸿蒙的类与枚举统一使用 `@KNExportClass(exportAll = true)`，接口使用 `@KNExportInterface(exportAll = true)`。
- 仅在无法导出给 ArkTS 的公开成员（如各 `*Store` 的 `state: StateFlow<...>`）上标注 `@KNHide`；内部成员通过 `internal`/`private` 自动排除。
- 不在类成员上零散使用 `@KNExportField` 或 `@KNExportFunction`（`@KNExportFunction` 仅用于顶层导出函数，除非确实需要自定义别名或集合代理等特殊参数）。
