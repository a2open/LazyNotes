import SwiftUI

/// 统一用户方形圆角头像组件，适用于首页顶栏、笔记气泡与个人主页。
struct UserAvatar: View {
    /// 头像来源（远端 HTTPS 链接或本地临时文件路径）；为 `nil`、不可达或解码失败时自动回退默认人像占位图。
    let avatarPath: String?
    /// 头像正方形边长，默认 `39`（与笔记气泡行对齐）。
    let size: CGFloat
    /// 圆角半径，默认 `6`。
    let cornerRadius: CGFloat

    @Environment(\.timelineColors) private var palette
    @Environment(\.displayScale) private var displayScale

    init(
        avatarPath: String? = nil,
        size: CGFloat = 39,
        cornerRadius: CGFloat = 6
    ) {
        self.avatarPath = avatarPath
        self.size = size
        self.cornerRadius = cornerRadius
    }

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)
        let targetPixels = max(1, (size * displayScale).rounded())

        AppImage(
            source: avatarPath,
            targetMaxPixelSize: targetPixels,
            contentMode: .fill
        ) {
            defaultPlaceholder(shape: shape)
        }
        .frame(width: size, height: size)
        .clipShape(shape)
    }

    private func defaultPlaceholder(shape: RoundedRectangle) -> some View {
        shape
            .fill(palette.avatarBackground)
            .overlay(
                Image(systemName: "person.fill")
                    .font(.system(size: size * 0.51))
                    .foregroundStyle(palette.avatarInk)
            )
    }
}

#Preview("用户头像尺寸 · 浅色") {
    HStack(spacing: 12) {
        UserAvatar(size: 30, cornerRadius: 6)
        UserAvatar(size: 39, cornerRadius: 6)
        UserAvatar(size: 52, cornerRadius: 8)
    }
    .padding(16)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("用户头像尺寸 · 深色") {
    HStack(spacing: 12) {
        UserAvatar(size: 30, cornerRadius: 6)
        UserAvatar(size: 39, cornerRadius: 6)
        UserAvatar(size: 52, cornerRadius: 8)
    }
    .padding(16)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}
