# LazyNotes iOS

## SwiftUI

- 具有独立职责的 UI 优先拆分为独立 `struct: View`。
- `private func` 和计算属性适用于简单的局部视图。

## 状态管理

- 新增 SwiftUI 模型优先使用 `@Observable`，页面用 `@State` 持有模型。创建 Store 等有副作用的操作延迟到首次显示，避免随 View 初始化重复执行。

## Swift 扩展与作用域

- 按最小可见性声明辅助类型和方法。优先使用 `private`，仅在需要文件内共享时使用 `fileprivate`。文件内使用的辅助扩展也应限制在文件内。
- 避免为 `View`、`String`、`Array` 等基础协议或类型添加模块内可见的业务专属扩展。
- 业务专属的视图修饰行为优先封装为独立的 `ViewModifier`，通过 `.modifier(...)` 调用。
- 仅跨业务复用的通用 UI 能力适合通过模块内可见的 `extension View` 提供链式调用。

## UI 预览

使用 SwiftUI `#Preview`，遵循根目录的预览覆盖和虚构数据要求。
