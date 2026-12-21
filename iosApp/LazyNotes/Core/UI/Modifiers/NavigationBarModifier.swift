import SwiftUI

extension View {
    /// 配置统一的居中单行导航栏标题与常驻背景色，避免 iOS 默认仅在滚动时显示背景。
    /// - Parameter title: 导航栏居中展示的页面标题。
    func appNavigationBar(title: String) -> some View {
        modifier(AppNavigationBarModifier(title: title))
    }
}

private struct AppNavigationBarModifier: ViewModifier {
    let title: String

    @Environment(\.timelineColors) private var palette

    func body(content: Content) -> some View {
        content
            .navigationTitle(title)
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(palette.bar, for: .navigationBar)
            .toolbarBackgroundVisibility(.visible, for: .navigationBar)
    }
}

#Preview("导航栏 · 浅色") {
    NavigationStack {
        Color(red: 0xED / 255.0, green: 0xED / 255.0, blue: 0xED / 255.0)
            .ignoresSafeArea()
            .appNavigationBar(title: "聊天信息")
    }
    .preferredColorScheme(.light)
}

#Preview("导航栏 · 深色") {
    NavigationStack {
        Color(red: 0x11 / 255.0, green: 0x11 / 255.0, blue: 0x11 / 255.0)
            .ignoresSafeArea()
            .appNavigationBar(title: "聊天信息")
    }
    .preferredColorScheme(.dark)
}
