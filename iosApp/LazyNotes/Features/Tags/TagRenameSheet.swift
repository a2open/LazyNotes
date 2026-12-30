import LazyNotesShared
import SwiftUI

/// 仅在有重命名草稿时展示表单，空字符串表示用户正在编辑空名称。
struct TagRenameSheetModifier: ViewModifier {
    let draft: String?
    let writing: Bool
    let loading: Bool
    let error: TagError?
    let readFailed: Bool
    let canConfirm: Bool
    let onUpdateRenameInput: (String) -> Void
    let onCancel: () -> Void
    let onSave: () -> Void
    let onRetryRead: () -> Void

    func body(content: Content) -> some View {
        content.sheet(isPresented: isPresented) {
            if let draft {
                TagRenameSheet(
                    name: Binding(get: { draft }, set: { onUpdateRenameInput($0) }),
                    writing: writing,
                    loading: loading,
                    readFailed: readFailed,
                    error: error,
                    canConfirm: canConfirm,
                    onCancel: onCancel,
                    onSave: onSave,
                    onRetryRead: onRetryRead
                )
                .interactiveDismissDisabled(writing)
                .presentationDetents([.medium, .large])
            }
        }
    }

    private var isPresented: Binding<Bool> {
        Binding(
            get: { draft != nil },
            set: { presented in
                if !presented, draft != nil, !writing { onCancel() }
            }
        )
    }
}

/// 标签重命名表单。校验或写入失败时保留输入，写入成功后由 Store 关闭。
private struct TagRenameSheet: View {
    @Binding var name: String
    let writing: Bool
    let loading: Bool
    let readFailed: Bool
    let error: TagError?
    let canConfirm: Bool
    let onCancel: () -> Void
    let onSave: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette
    @FocusState private var focused: Bool

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("请输入新标签名", text: $name)
                        .focused($focused)
                        .disabled(writing)
                        .submitLabel(.done)
                        .onSubmit { if canConfirm { onSave() } }
                } header: {
                    Text("标签名称")
                } footer: {
                    if let errorMessage {
                        Text(errorMessage).foregroundStyle(palette.danger)
                    }
                }
                if readFailed {
                    Button(loading ? "正在重新加载…" : "标签加载失败，点击重试", action: onRetryRead)
                        .disabled(loading || writing)
                }
            }
            .navigationTitle("重命名标签")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消", action: onCancel).disabled(writing)
                }
                ToolbarItem(placement: .confirmationAction) {
                    if writing {
                        ProgressView().accessibilityLabel("正在保存")
                    } else {
                        Button("保存", action: onSave).disabled(!canConfirm)
                    }
                }
            }
            .onAppear { focused = true }
        }
    }

    private var errorMessage: String? {
        switch error {
        case .nameConflict: "已存在同名标签，请换一个名称"
        case .invalidName: "标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」"
        case .writeFailed: "保存失败，请重试"
        default: nil
        }
    }
}

private struct TagRenamePreview: View {
    @State var name: String
    let conflict: Bool

    var body: some View {
        TagRenameSheet(
            name: $name,
            writing: false,
            loading: false,
            readFailed: false,
            error: conflict ? .nameConflict : nil,
            canConfirm: true,
            onCancel: {},
            onSave: {},
            onRetryRead: {}
        )
    }
}

#Preview("重命名 · 浅色") {
    TagRenamePreview(name: "工作", conflict: false).preferredColorScheme(.light)
}

#Preview("重名冲突 · 深色") {
    TagRenamePreview(name: "灵感", conflict: true).preferredColorScheme(.dark)
}
