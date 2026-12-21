import SwiftUI

/// 每次展示单独标识，连续展示相同内容时也会重新计时。
struct ToastMessage: Identifiable {
    /// 单次展示唯一标识，供 `.task(id:)` 在重复文案时重新计时。
    let id = UUID()
    /// 提示条展示的文案。
    let message: String
}

extension View {
    /// 在当前视图底部显示短提示，相同文案再次触发时重新计时。
    func toast(_ message: Binding<ToastMessage?>) -> some View {
        modifier(ToastModifier(toast: message))
    }
}

private struct ToastModifier: ViewModifier {
    @Binding var toast: ToastMessage?

    func body(content: Content) -> some View {
        content.overlay(alignment: .bottom) {
            if let current = toast {
                Text(current.message)
                    .font(.system(size: 14))
                    .foregroundStyle(.white)
                    .padding(.horizontal, 15)
                    .padding(.vertical, 9)
                    .background(
                        RoundedRectangle(cornerRadius: 8, style: .continuous)
                            .fill(Color(white: 34.0 / 255.0).opacity(0.9))
                    )
                    .padding(.bottom, 16)
                    .allowsHitTesting(false)
                    .task(id: current.id) {
                        // 新提示或视图离开时，SwiftUI 会取消旧任务。
                        try? await Task.sleep(for: .seconds(2))
                        guard !Task.isCancelled, toast?.id == current.id else { return }
                        toast = nil
                    }
            }
        }
    }
}

#Preview("复制提示 · 浅色") {
    Color.white
        .toast(.constant(ToastMessage(message: "已复制")))
        .preferredColorScheme(.light)
}

#Preview("写入失败 · 深色") {
    Color.black
        .toast(.constant(ToastMessage(message: "保存失败，请重试")))
        .preferredColorScheme(.dark)
}
