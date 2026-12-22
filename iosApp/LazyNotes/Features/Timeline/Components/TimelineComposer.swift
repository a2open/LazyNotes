import SwiftUI
import LazyNotesShared

/// 输入栏渲染所需的最小不可变值状态，避免直接接收跨语言引用对象 `TimelineState`。
struct TimelineComposerState: Equatable {
    let isEditing: Bool
    let canWrite: Bool
    /// 编辑保存、删除或确认期间冻结草稿与取消操作，新增和重试不冻结。
    let isInputFrozen: Bool
    let isDisabled: Bool

    init(
        isEditing: Bool = false,
        canWrite: Bool = true,
        isInputFrozen: Bool = false,
        isDisabled: Bool = false
    ) {
        self.isEditing = isEditing
        self.canWrite = canWrite
        self.isInputFrozen = isInputFrozen
        self.isDisabled = isDisabled
    }
}

/// 随输入栏释放，只在主线程复用最近一次展示校验，提交时仍由 Store 独立复核。
@MainActor
private final class ComposerValidationCache {
    private var last: (text: String, editing: Bool, status: tags.NoteInputStatus)?

    /// 仅文本和模式均未变化时复用结果。同一段「正文 #工作」在新建时提取标签，编辑时全部计入正文。
    func status(for text: String, editing: Bool) -> tags.NoteInputStatus {
        // Swift 字符串相等允许规范等价，标签去重依赖原始拼写，需区分组合与预组字符。
        if let last, last.editing == editing, last.text.utf8.elementsEqual(text.utf8) {
            return last.status
        }
        let status = tags.TagInputRules.shared.validate(input: text, editing: editing)
        last = (text, editing, status)
        return status
    }
}

/// 底部输入栏：支持多行换行、编辑态提示条与「发送/保存」按钮；不持久化任何输入草稿。
struct TimelineComposer: View {
    let state: TimelineComposerState
    @Binding var text: String
    let isFocused: FocusState<Bool>.Binding
    let onSubmit: () -> Void
    let onCancelEdit: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var validation = ComposerValidationCache()

    var body: some View {
        let hasContent = text.contains { !$0.isWhitespace }
        let status = validation.status(for: text, editing: state.isEditing)
        let canSubmit = state.canWrite && status.canSubmit
        VStack(spacing: 0) {
            Rectangle()
                .fill(palette.divider)
                .frame(height: 0.5)

            if state.isEditing {
                HStack {
                    Text("正在编辑")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(palette.highlight)
                    Spacer()
                    Button("取消", action: onCancelEdit)
                        .font(.system(size: 13))
                        .foregroundStyle(palette.muted)
                        .disabled(state.isInputFrozen)
                }
                .padding(.horizontal, 14)
                .padding(.top, 8)
                .padding(.bottom, 2)
            } else if hasContent && !status.hasBody {
                Text("仅标签无法发送，请补充正文")
                    .font(.system(size: 12))
                    .foregroundStyle(palette.muted)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(.horizontal, 14)
                    .padding(.top, 6)
            }

            inputCounter(status)
            HStack(alignment: .bottom, spacing: 10) {
                inputField
                if state.isEditing || hasContent {
                    Button(action: onSubmit) {
                        Text(state.isEditing ? "保存" : "发送")
                            .font(.system(size: 15, weight: .medium))
                            .foregroundStyle(.white)
                            .padding(.horizontal, 14)
                            .frame(height: 40)
                            .background(
                                RoundedRectangle(cornerRadius: 7, style: .continuous)
                                    .fill(palette.primary)
                            )
                    }
                    .disabled(!canSubmit)
                    .opacity(canSubmit ? 1.0 : 0.4)
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 9)
        }
        .background(palette.bar.ignoresSafeArea(edges: .bottom))
    }

    private func inputCounter(_ status: tags.NoteInputStatus) -> some View {
        var summary = "\(status.bodyCount)/\(status.bodyLimit) 字"
        if status.excess > 0 { summary += "，超出 \(status.excess) 字" }
        if status.tagCount > 0 { summary += " · 标签 \(status.tagCount)/\(status.tagLimit)" }
        if status.tooManyTags { summary += "，请移除多余标签" }
        return Text(summary)
            .font(.system(size: 12))
            .foregroundStyle(status.excess > 0 || status.tooManyTags ? palette.danger : palette.muted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 14)
            .padding(.top, 5)
    }

    private var inputField: some View {
        // 用隐藏 Text 驱动多行高度自适应（40pt~124pt），不干预 TextEditor 的中文输入法组合态。
        let textBinding = Binding<String>(
            get: { text },
            set: { newValue in
                // 冻结时拦截绑定写入，避免禁用 TextEditor 导致键盘先收起再弹出。
                guard !state.isInputFrozen else { return }
                text = newValue
            }
        )
        let sizingText = text.isEmpty ? " " : (text.hasSuffix("\n") ? text + " " : text)
        return ZStack(alignment: .topLeading) {
            Text(sizingText)
                .font(.system(size: 16))
                .padding(.horizontal, 10)
                .padding(.vertical, 10)
                .frame(maxWidth: .infinity, minHeight: 40, maxHeight: 124, alignment: .leading)
                .hidden()

            TextEditor(text: textBinding)
                .font(.system(size: 16))
                .foregroundStyle(palette.ink)
                .scrollContentBackground(.hidden)
                .padding(.horizontal, 6)
                .padding(.vertical, 2)
                .frame(minHeight: 40, maxHeight: 124)
                .focused(isFocused)
                .disabled(state.isDisabled)
                .accessibilityLabel("笔记输入框")

            if text.isEmpty {
                Text("记下此刻…")
                    .font(.system(size: 16))
                    .foregroundStyle(palette.muted)
                    .padding(.horizontal, 11)
                    .padding(.vertical, 10)
                    .allowsHitTesting(false)
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        .background(
            RoundedRectangle(cornerRadius: 7, style: .continuous)
                .fill(palette.surface)
        )
    }
}

/// 预览独立持有文本与焦点状态，避免重绘时重置输入。
private struct ComposerPreview: View {
    let state: TimelineComposerState
    @State private var text: String
    @FocusState private var focused: Bool

    init(state: TimelineComposerState = TimelineComposerState(), initialText: String = "") {
        self.state = state
        _text = State(initialValue: initialText)
    }

    var body: some View {
        TimelineComposer(
            state: state,
            text: $text,
            isFocused: $focused,
            onSubmit: {},
            onCancelEdit: {}
        )
    }
}

#Preview("输入栏超限 · 浅色") {
    ComposerPreview(initialText: String(repeating: "字", count: 1001))
        .preferredColorScheme(.light)
}

#Preview("标签超限 · 深色") {
    ComposerPreview(initialText: "正文" + (1...10).map { " #标签\($0)" }.joined())
        .preferredColorScheme(.dark)
}

#Preview("输入栏 · 浅色") {
    ComposerPreview()
        .preferredColorScheme(.light)
}

#Preview("输入有内容 · 深色") {
    ComposerPreview(initialText: "记得买牛奶\n还有晚饭要提前准备")
        .preferredColorScheme(.dark)
}

#Preview("编辑栏 · 浅色") {
    ComposerPreview(
        state: TimelineComposerState(isEditing: true),
        initialText: "周末去骑车，记得带相机"
    )
    .preferredColorScheme(.light)
}

#Preview("编辑冻结 · 深色") {
    ComposerPreview(
        state: TimelineComposerState(isEditing: true, canWrite: false, isInputFrozen: true),
        initialText: "正在保存的内容…"
    )
    .preferredColorScheme(.dark)
}
