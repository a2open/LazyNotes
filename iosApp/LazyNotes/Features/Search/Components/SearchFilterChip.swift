import SwiftUI

/// 日期和标签共用的筛选按钮，向辅助功能提供选中状态。
struct SearchFilterChip: View {
    let label: String
    /// 是否处于选中态；同时映射为辅助功能 `.isSelected` 特征。
    let selected: Bool
    let action: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 14))
                .foregroundStyle(selected ? palette.link : palette.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    RoundedRectangle(cornerRadius: 7, style: .continuous)
                        .fill(selected ? palette.chipBackground : palette.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 7, style: .continuous)
                        .stroke(selected ? palette.link : .clear, lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? .isSelected : [])
    }
}

#Preview("未选中 · 浅色") {
    SearchFilterChip(label: "今天", selected: false) {}
        .preferredColorScheme(.light)
}

#Preview("已选中 · 深色") {
    SearchFilterChip(label: "今天", selected: true) {}
        .preferredColorScheme(.dark)
}
