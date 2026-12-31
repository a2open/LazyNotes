import SwiftUI

/// 通用入口/设置列表行：支持可选左侧图标、主标题、右侧辅助文案、右箭头与危险态样式。
/// 适用于聊天信息、个人主页、设置等分组入口列表。
struct ActionRow<LeadingIcon: View>: View {
    /// 左侧主标题，超长时单行省略。
    let title: String
    /// 右侧辅助文案，为 `nil` 时不占位。
    let trailingText: String?
    /// 是否显示右侧进入箭头。
    let showChevron: Bool
    /// 是否使用危险操作配色（如删除、注销）。
    let destructive: Bool
    /// 是否可交互；禁用时半透明且不可点击。
    let enabled: Bool
    /// 整行点击回调，仅在 `enabled` 为 `true` 时触发。
    let action: () -> Void
    private let leadingIcon: () -> LeadingIcon

    @Environment(\.timelineColors) private var palette

    /// 创建支持自定义左侧图标插槽的通用入口行。
    /// - Parameter leadingIcon: 自定义左侧图标视图构造器。
    init(
        title: String,
        trailingText: String? = nil,
        showChevron: Bool = true,
        destructive: Bool = false,
        enabled: Bool = true,
        action: @escaping () -> Void,
        @ViewBuilder leadingIcon: @escaping () -> LeadingIcon
    ) {
        self.title = title
        self.trailingText = trailingText
        self.showChevron = showChevron
        self.destructive = destructive
        self.enabled = enabled
        self.action = action
        self.leadingIcon = leadingIcon
    }

    var body: some View {
        Button(action: action) {
            HStack(spacing: 0) {
                if LeadingIcon.self != EmptyView.self {
                    leadingIcon()
                        .frame(width: 22)
                        .padding(.trailing, 14)
                }
                Text(title)
                    .font(.system(size: 16))
                    .foregroundStyle(destructive ? palette.danger : palette.ink)
                    .lineLimit(1)
                Spacer(minLength: 10)
                if let trailingText {
                    Text(trailingText)
                        .font(.system(size: 14))
                        .foregroundStyle(palette.muted)
                        .lineLimit(1)
                }
                if showChevron {
                    Image(systemName: "chevron.right")
                        .font(.system(size: 13, weight: .semibold))
                        .foregroundStyle(palette.muted)
                        .padding(.leading, 8)
                }
            }
            .padding(.horizontal, 17)
            .padding(.vertical, 15)
            .background(palette.surface)
            .opacity(enabled ? 1.0 : 0.5)
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .disabled(!enabled)
    }
}

/// 入口行默认 SF Symbol 左侧图标。
struct ActionRowSymbolIcon: View {
    /// 左侧 SF Symbol 图标名称。
    let systemName: String
    /// 是否跟随危险操作配色渲染图标。
    let destructive: Bool

    @Environment(\.timelineColors) private var palette

    var body: some View {
        Image(systemName: systemName)
            .font(.system(size: 17))
            .foregroundStyle(destructive ? palette.danger : palette.ink)
    }
}

extension ActionRow where LeadingIcon == EmptyView {
    /// 无左侧图标的便捷构造器。
    init(
        title: String,
        trailingText: String? = nil,
        showChevron: Bool = true,
        destructive: Bool = false,
        enabled: Bool = true,
        action: @escaping () -> Void
    ) {
        self.init(
            title: title,
            trailingText: trailingText,
            showChevron: showChevron,
            destructive: destructive,
            enabled: enabled,
            action: action,
            leadingIcon: { EmptyView() }
        )
    }
}

extension ActionRow where LeadingIcon == ActionRowSymbolIcon {
    /// 使用 SF Symbol 作为左侧图标的便捷构造器。
    /// - Parameter systemImage: 左侧展示的 SF Symbol 图标名称。
    init(
        title: String,
        systemImage: String,
        trailingText: String? = nil,
        showChevron: Bool = true,
        destructive: Bool = false,
        enabled: Bool = true,
        action: @escaping () -> Void
    ) {
        self.init(
            title: title,
            trailingText: trailingText,
            showChevron: showChevron,
            destructive: destructive,
            enabled: enabled,
            action: action,
            leadingIcon: {
                ActionRowSymbolIcon(systemName: systemImage, destructive: destructive)
            }
        )
    }
}

private struct ActionRowPreviewContent: View {
    @Environment(\.timelineColors) private var palette

    var body: some View {
        VStack(spacing: 0) {
            ActionRow(title: "查看聊天记录", systemImage: "magnifyingglass", action: {})
            Rectangle().fill(palette.divider).frame(height: 0.5).padding(.leading, 53)
            ActionRow(title: "标签管理", systemImage: "tag", trailingText: "12", action: {})
            Rectangle().fill(palette.divider).frame(height: 0.5).padding(.leading, 17)
            ActionRow(title: "手动同步", trailingText: "已同步", action: {})
            Rectangle().fill(palette.divider).frame(height: 0.5).padding(.leading, 17)
            ActionRow(title: "注销账号", showChevron: false, destructive: true, action: {})
        }
        .padding(.vertical, 12)
        .background(palette.background)
    }
}

#Preview("通用入口行 · 浅色") {
    ActionRowPreviewContent()
        .preferredColorScheme(.light)
}

#Preview("通用入口行 · 深色") {
    ActionRowPreviewContent()
        .preferredColorScheme(.dark)
}
