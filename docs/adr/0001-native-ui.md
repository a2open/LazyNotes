# 各端使用原生 UI，KMP 共享业务逻辑和数据层

LazyNotes 同时承担 SwiftUI 学习和 KMP 实践目标。Android 使用 Jetpack Compose，iOS 使用 SwiftUI，笔记业务规则和数据层由 KMP 共享。相比共享整套 UI，这项选择需要分别实现和验证两端的交互，也让两端可以独立处理键盘、手势和系统相册。

[鸿蒙接入](../architecture/v0.4.md)沿用这一边界。界面用 ArkTS 和 ArkUI，Kotlin/Native 通过 AKInterop 提供业务入口。v0.4 只验证单页本地读写，v0.5 接入共享 Store 并完成原生页面。现有 Compose 和 SwiftUI 页面保留。
