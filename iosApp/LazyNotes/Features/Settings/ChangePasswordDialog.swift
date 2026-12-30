import LazyNotesShared
import SwiftUI

/// 弹窗仅观察本次改密会话，离开时释放在途请求。
struct ChangePasswordDialog: View {
    let store: ChangePasswordStore
    @State private var state: ChangePasswordState

    init(store: ChangePasswordStore) {
        self.store = store
        _state = State(initialValue: store.state.value)
    }

    var body: some View {
        ChangePasswordForm(
            busy: state.busy,
            sent: state.sent,
            completed: state.completed,
            message: state.message,
            onSendCode: { store.sendCode() },
            onSubmit: { old, password, confirmation, code in
                store.submit(old: old, password: password, confirmation: confirmation, code: code)
            }
        )
        .interactiveDismissDisabled(state.busy)
        .task { await store.state.observe { state = $0 } }
        .onDisappear { store.close() }
    }
}

/// 密码和验证码仅存于弹窗内，提交完成后销毁输入视图。
private struct ChangePasswordForm: View {
    let busy: Bool
    let sent: Bool
    let completed: Bool
    let message: String
    let onSendCode: () -> Void
    let onSubmit: (String, String, String, String) -> Void
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            Form {
                if !completed {
                    PasswordFields(sent: sent, onSendCode: onSendCode, onSubmit: onSubmit)
                        .disabled(busy)
                }
                if busy { ProgressView("处理中…") }
                if !message.isEmpty { Text(message) }
            }
            .navigationTitle("修改密码")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(completed ? "完成" : "取消") { dismiss() }.disabled(busy)
                }
            }
        }
    }
}

private struct PasswordFields: View {
    let sent: Bool
    let onSendCode: () -> Void
    let onSubmit: (String, String, String, String) -> Void
    @State private var old = ""
    @State private var password = ""
    @State private var confirmation = ""
    @State private var code = ""

    var body: some View {
        Section {
            SecureField("当前密码", text: $old).textContentType(.password)
            SecureField("新密码", text: $password).textContentType(.newPassword)
            SecureField("确认新密码", text: $confirmation).textContentType(.newPassword)
        }
        Section {
            HStack {
                TextField("邮箱验证码", text: $code)
                    .keyboardType(.numberPad)
                    .textContentType(.oneTimeCode)
                Button(sent ? "重新发送" : "获取验证码") {
                    code = ""
                    onSendCode()
                }
                .buttonStyle(.borderless)
            }
        }
        Button("确认修改") { onSubmit(old, password, confirmation, code) }
            .disabled(!sent || code.isEmpty)
    }
}

#Preview("修改密码 · 浅色") {
    ChangePasswordForm(
        busy: false,
        sent: false,
        completed: false,
        message: "",
        onSendCode: {},
        onSubmit: { _, _, _, _ in }
    )
    .preferredColorScheme(.light)
}

#Preview("修改密码 · 深色") {
    ChangePasswordForm(
        busy: false,
        sent: true,
        completed: false,
        message: "验证码已发送至绑定邮箱",
        onSendCode: {},
        onSubmit: { _, _, _, _ in }
    )
    .preferredColorScheme(.dark)
}
