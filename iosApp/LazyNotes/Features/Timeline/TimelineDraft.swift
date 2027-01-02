import Combine
import Foundation
import LazyNotesShared

/// 仅输入栏观察草稿，键入不发布页面变更。
@MainActor
final class TimelineDraft: ObservableObject {
    @Published var text: String {
        // 每次写入都失效，避免 Swift 将原始拼写不同的规范等价字符串视为相同标签。
        didSet { cachedFeedback = nil }
    }
    /// 共享层回填非空白编辑正文时递增，普通输入不变；驱动输入栏一次性聚焦，无需回执。
    @Published private(set) var focusToken: UInt = 0

    private var cachedFeedback: (editing: Bool, value: ComposerFeedback)?

    /// 回填和模式切换可能分开发生，输入栏按当前模式读取时才跨语言校验。
    func feedback(editing: Bool) -> ComposerFeedback {
        if let cachedFeedback, cachedFeedback.editing == editing {
            return cachedFeedback.value
        }
        let value = TimelineFeedbackKt.composerFeedback(text: text, editing: editing)
        cachedFeedback = (editing, value)
        return value
    }

    /// 只有共享层回填非空白正文时才请求聚焦，清空草稿不打断当前焦点。
    func replaceDraft(_ text: String) {
        self.text = text
        if !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            focusToken &+= 1
        }
    }

    init(_ text: String = "") {
        self.text = text
    }
}
