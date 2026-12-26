import SwiftUI

/// 延迟创建并持有页面级 `ObservableObject` 模型，避免 `View` 结构体反复初始化时误建 KMP Store。
struct ViewModelHost<Model: ObservableObject, Content: View>: View {
    @StateObject private var model: Model
    private let content: (Model) -> Content

    /// - Parameters:
    ///   - make: 仅在视图首次显示时调用的模型工厂闭包。
    ///   - content: 接收已创建模型并构建页面内容的视图闭包。
    init(
        _ make: @escaping () -> Model,
        @ViewBuilder content: @escaping (Model) -> Content
    ) {
        // StateObject 的自动闭包仅在 SwiftUI 首次挂载时求值。
        _model = StateObject(wrappedValue: make())
        self.content = content
    }

    var body: some View {
        content(model)
    }
}
