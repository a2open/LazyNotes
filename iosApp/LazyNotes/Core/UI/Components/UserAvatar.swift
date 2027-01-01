import SwiftUI

/// 方形圆角头像。
struct UserAvatar: View {
    /// 本地路径或远程链接，缺失或加载失败时显示默认人像。
    let avatarPath: String?
    /// 默认边长与时间线气泡行对齐。
    let size: CGFloat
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
