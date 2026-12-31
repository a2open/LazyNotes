import LazyNotesShared
import SwiftUI

/// 输入关键词或一键清空，文本由检索页持有。
struct SearchKeywordField: View {
    /// 当前搜索关键词文本；非空时显示右侧清除按钮（辅助标签「清除关键词」）。
    let keyword: String
    /// 与父页面共享的输入框焦点绑定，供点击空白或滚动时收起键盘。
    let isFocused: FocusState<Bool>.Binding
    let onUpdateKeyword: (String) -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        let keywordBinding = Binding<String>(
            get: { keyword },
            set: { onUpdateKeyword($0) }
        )
        HStack(spacing: 8) {
            Image(systemName: "magnifyingglass")
                .foregroundStyle(palette.muted)
            TextField("搜索笔记内容", text: keywordBinding)
                .font(.system(size: 15))
                .foregroundStyle(palette.ink)
                .focused(isFocused)
                .submitLabel(.search)
                // 关键词已实时回传，提交时只收起键盘。
                .onSubmit { isFocused.wrappedValue = false }
                .accessibilityLabel("搜索输入框")
            if !keyword.isEmpty {
                Button {
                    onUpdateKeyword("")
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .foregroundStyle(palette.muted)
                }
                .buttonStyle(.plain)
                .accessibilityLabel("清除关键词")
            }
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 10)
        .background(
            RoundedRectangle(cornerRadius: 8, style: .continuous)
                .fill(palette.surface)
        )
    }
}

private struct SearchKeywordPreview: View {
    let keyword: String
    @FocusState private var focused: Bool

    var body: some View {
        SearchKeywordField(keyword: keyword, isFocused: $focused, onUpdateKeyword: { _ in })
            .padding()
    }
}

#Preview("空关键词 · 浅色") {
    SearchKeywordPreview(keyword: "").preferredColorScheme(.light)
}

#Preview("可清除 · 深色") {
    SearchKeywordPreview(keyword: "骑行").preferredColorScheme(.dark)
}
