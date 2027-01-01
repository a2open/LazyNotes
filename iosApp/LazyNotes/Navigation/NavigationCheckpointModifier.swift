import SwiftUI

extension View {
    /// 在当前栈页面登记检查点。带值返回到本页时调用一次，普通返回不触发。
    func navigationCheckpoint<Value>(
        _ checkpoint: NavigationCheckpoint<Value>,
        onReturn: @escaping (Value) -> Void
    ) -> some View {
        modifier(NavigationCheckpointModifier(checkpoint: checkpoint, onReturn: onReturn))
    }
}

private struct NavigationCheckpointModifier<Value>: ViewModifier {
    let checkpoint: NavigationCheckpoint<Value>
    let onReturn: (Value) -> Void
    @EnvironmentObject private var navigator: AppNavigator
    /// 页面被遮盖后清空，检查点本身继续由导航栈保留。
    @State private var visibleDepth: Int?

    func body(content: Content) -> some View {
        content
            .onAppear {
                visibleDepth = navigator.path.count
                activate()
            }
            .onDisappear { visibleDepth = nil }
            .onChange(of: navigator.path.count) { depth in
                // 推入动画结束前就返回时，原页面可能一直可见，不会再触发 onAppear。
                if depth == visibleDepth { activate() }
            }
    }

    private func activate() {
        if let value = navigator.activate(checkpoint) {
            onReturn(value)
        }
    }
}
