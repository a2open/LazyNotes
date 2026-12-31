# LazyNotes iOS

## SwiftUI

- 开发、重构或审核生产代码中的 SwiftUI 时，如当前环境已安装 `swiftui-performance-audit` 技能则优先使用，避免过度优化。仅涉及测试或构建配置时无需使用。
- 具有独立职责的 UI 优先拆分为独立 `struct: View`。
- `private func` 和计算属性适用于简单的局部视图。

## 公共目录分类（`LazyNotes/Core`）

跨页面复用的 UI 与基础能力按职责存放，不再全部平铺在 `Core/UI`：

- `Core/UI/Theme`：应用主题与配色 token（如 `TimelineTheme`）。
- `Core/UI/Components`：通用基础交互与展示组件（如 `ActionRow`、后续通用弹窗/按钮/胶囊等）。
- `Core/UI/Layouts`：通用布局与状态容器（如 `StateLayout`、`FlowLayout`）。
- `Core/UI/Image`：图片与头像缓存配置（如 `AppImageCache`）。
- `Core/UI/Modifiers`：跨业务复用的通用 `ViewModifier`（如 `ToastModifier`）。
- `Core/UI/Format`：展示层格式化工具（如 `NoteTimeFormatter`）。
- `Core/State`：共享层订阅与通用状态支撑（如 `StoreObservation.swift` 中的 `StateFlow.observe` 与 `ViewModelHost`）。

## 状态管理

- 兼容 iOS 16.0，页面模型遵循 `ObservableObject`，仅使用 `@Published` 发布界面依赖的字段。由 `ViewModelHost` 通过 `@StateObject` 持有，借用模型的子视图按需使用 `@ObservedObject`。输入草稿由输入区独立观察。创建 Store 等有副作用的操作延迟到首次显示，避免随 View 初始化重复执行。

## Swift 扩展与作用域

- 按最小可见性声明辅助类型和方法。优先使用 `private`，仅在需要文件内共享时使用 `fileprivate`。文件内使用的辅助扩展也应限制在文件内。
- 禁止为 `View`、`String`、`Array` 等基础协议或类型添加模块内可见的业务专属扩展。
- 业务专属的视图修饰行为优先封装为独立的 `ViewModifier`，通过 `.modifier(...)` 调用。
- 仅跨业务复用的通用 UI 能力适合通过模块内可见的 `extension View` 提供链式调用。

## UI 预览

使用 SwiftUI `#Preview`，遵循根目录的预览覆盖和虚构数据要求。
