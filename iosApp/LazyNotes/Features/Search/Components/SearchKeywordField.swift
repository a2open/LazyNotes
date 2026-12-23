import SwiftUI
import LazyNotesShared

/// 输入关键词或一键清空，文本由检索页持有。
struct SearchKeywordField: View {
    let keyword: String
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
                Button { onUpdateKeyword("") } label: {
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

#Preview("空关键词 · 浅色") {
    @Previewable @FocusState var focused: Bool
    SearchKeywordField(keyword: "", isFocused: $focused, onUpdateKeyword: { _ in })
        .padding()
        .preferredColorScheme(.light)
}

#Preview("可清除 · 深色") {
    @Previewable @FocusState var focused: Bool
    SearchKeywordField(keyword: "骑行", isFocused: $focused, onUpdateKeyword: { _ in })
        .padding()
        .preferredColorScheme(.dark)
}
