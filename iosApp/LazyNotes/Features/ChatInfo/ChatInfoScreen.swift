import SwiftUI

/// 聊天信息页：无独立业务 Store，仅提供「查看聊天记录」与「标签管理」两个导航入口。
/// 按 v0.2 版本范围隐藏图片、个人主页与清空入口。
struct ChatInfoScreen: View {
    let onOpenSearch: () -> Void
    let onOpenTagManagement: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                ActionRow(title: "查看聊天记录", systemImage: "magnifyingglass", action: onOpenSearch)
                Rectangle()
                    .fill(palette.divider)
                    .frame(height: 0.5)
                    .padding(.leading, 53)
                ActionRow(title: "标签管理", systemImage: "tag", action: onOpenTagManagement)
            }
            .background(palette.surface)
            .padding(.top, 12)
        }
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: "聊天信息")
    }
}

#Preview("聊天信息 · 浅色") {
    NavigationStack {
        ChatInfoScreen(onOpenSearch: {}, onOpenTagManagement: {})
    }
    .preferredColorScheme(.light)
}

#Preview("聊天信息 · 深色") {
    NavigationStack {
        ChatInfoScreen(onOpenSearch: {}, onOpenTagManagement: {})
    }
    .preferredColorScheme(.dark)
}
