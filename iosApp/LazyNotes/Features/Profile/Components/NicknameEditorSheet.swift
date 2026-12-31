import LazyNotesShared
import SwiftUI

/// 仅在存在昵称草稿时展示编辑表单；留空保存可恢复默认首页标题与称呼。
struct NicknameEditorSheetModifier: ViewModifier {
    /// 当前编辑中的昵称草稿；为 `nil` 时不展示表单，空字符串表示准备恢复默认昵称。
    let draft: String?
    /// 是否正在提交保存；为 `true` 时禁用编辑与下拉关闭。
    let saving: Bool
    /// 当前草稿是否满足保存条件（非提交中且未超字数上限）。
    let canSave: Bool
    /// 昵称校验或保存失败原因；为 `nil` 时展示默认说明。
    let error: ProfileError?
    let onUpdateDraft: (String) -> Void
    let onDismiss: () -> Void
    let onSave: () -> Void

    func body(content: Content) -> some View {
        content.sheet(isPresented: isPresented) {
            if let draft {
                NicknameEditorSheet(
                    draft: Binding(get: { draft }, set: { onUpdateDraft($0) }),
                    saving: saving,
                    canSave: canSave,
                    error: error,
                    onCancel: onDismiss,
                    onSave: onSave
                )
                .interactiveDismissDisabled(saving)
                .presentationDetents([.medium])
            }
        }
    }

    private var isPresented: Binding<Bool> {
        Binding(
            get: { draft != nil },
            set: { presented in
                if !presented, draft != nil, !saving { onDismiss() }
            }
        )
    }
}

/// 昵称编辑表单：校验超限或保存失败时保留输入，保存成功后由 Store 关闭。
private struct NicknameEditorSheet: View {
    @Binding var draft: String
    let saving: Bool
    let canSave: Bool
    let error: ProfileError?
    let onCancel: () -> Void
    let onSave: () -> Void

    @Environment(\.timelineColors) private var palette
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("留空恢复默认标题", text: $draft)
                        .focused($focused)
                        .disabled(saving)
                        .submitLabel(.done)
                        .onSubmit { if canSave { onSave() } }
                } header: {
                    Text("自定义昵称")
                } footer: {
                    if let message = errorMessage {
                        Text(message).foregroundStyle(palette.danger)
                    } else {
                        Text("留空后首页恢复「懒人笔记」，个人主页恢复「懒人」。")
                            .foregroundStyle(palette.muted)
                    }
                }
            }
            .navigationTitle("修改昵称")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消", action: onCancel).disabled(saving)
                }
                ToolbarItem(placement: .confirmationAction) {
                    if saving {
                        ProgressView().accessibilityLabel("正在保存")
                    } else {
                        Button("保存", action: onSave).disabled(!canSave)
                    }
                }
            }
            .onAppear { focused = true }
        }
    }

    private var errorMessage: String? {
        switch error {
        case .nicknameTooLong: "昵称最多 \(ProfileStateKt.NICKNAME_LIMIT) 字"
        case .nicknameSaveFailed: "昵称保存失败，请重试"
        default: nil
        }
    }
}

private struct NicknameEditorPreview: View {
    @State var draft: String

    var body: some View {
        let tooLong = draft.count > Int(ProfileStateKt.NICKNAME_LIMIT)
        NicknameEditorSheet(
            draft: $draft,
            saving: false,
            canSave: !tooLong,
            error: tooLong ? .nicknameTooLong : nil,
            onCancel: {},
            onSave: {}
        )
    }
}

#Preview("修改昵称 · 浅色") {
    NicknameEditorPreview(draft: "小满").preferredColorScheme(.light)
}

#Preview("修改昵称超限 · 深色") {
    NicknameEditorPreview(
        draft: String(repeating: "字", count: Int(ProfileStateKt.NICKNAME_LIMIT) + 2)
    )
    .preferredColorScheme(.dark)
}
