# 两端使用原生 UI，KMP 共享业务逻辑和数据层

LazyNotes 同时承担 SwiftUI 学习和 KMP 实践目标。Android 使用 Jetpack Compose，iOS 使用 SwiftUI，笔记业务规则和数据层由 KMP 共享。相比共享整套 UI，这项选择需要分别实现和验证两端的交互，也让两端可以独立处理键盘、手势和系统相册。
