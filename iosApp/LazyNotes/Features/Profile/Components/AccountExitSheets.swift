import LazyNotesShared
import SwiftUI

/// 退出登录二次确认弹窗修饰器：明示保留云端与未同步数据，并支持存储清理失败后重试。
struct SignOutAlertModifier: ViewModifier {
    /// 退出登录确认弹窗状态；为 `nil` 时不展示弹窗。
    let dialog: SignOutDialogState?
    let onDismiss: () -> Void
    /// 点击「退出」或失败后「重试退出」回调。
    let onConfirm: () -> Void

    func body(content: Content) -> some View {
        content.alert("退出登录", isPresented: isPresented) {
            if let dialog {
                Button("取消", role: .cancel, action: onDismiss)
                    .disabled(!dialog.canDismiss)
                Button(dialog.failed ? "重试退出" : "退出", action: onConfirm)
                    .disabled(dialog.signingOut)
            }
        } message: {
            if dialog?.failed == true {
                Text("本机凭据清理失败，请确认设备已解锁后重试。")
            } else {
                Text("退出后将返回游客模式，不会删除云端账号与数据。本机未同步的笔记会保留在当前账号空间，重新登录后可继续同步。")
            }
        }
    }

    private var isPresented: Binding<Bool> {
        Binding(
            get: { dialog != nil },
            set: { presented in
                if !presented, let dialog, dialog.canDismiss { onDismiss() }
            }
        )
    }
}

/// 注销账号二次确认与邮箱复核表单修饰器，清理进行中禁用下拉关闭。
struct DeleteAccountSheetModifier: ViewModifier {
    /// 注销账号流程弹窗状态；为 `nil` 时不展示弹层。
    let dialog: DeleteAccountDialogState?
    let onSendCode: () -> Void
    let onUpdateCode: (String) -> Void
    let onDismiss: () -> Void
    /// 点击「确认注销」或在清理中断后重试续跑回调。
    let onConfirm: () -> Void

    func body(content: Content) -> some View {
        content.sheet(isPresented: isPresented) {
            if let dialog {
                DeleteAccountSheet(
                    dialog: dialog,
                    onSendCode: onSendCode,
                    onUpdateCode: onUpdateCode,
                    onDismiss: onDismiss,
                    onConfirm: onConfirm
                )
                .interactiveDismissDisabled(!dialog.canDismiss)
                .presentationDetents([.medium, .large])
            }
        }
    }

    private var isPresented: Binding<Bool> {
        Binding(
            get: { dialog != nil },
            set: { presented in
                if !presented, let dialog, dialog.canDismiss { onDismiss() }
            }
        )
    }
}

/// 注销账号独立表单：清晰区分影响说明、邮箱验证码复核、清理中断续跑与本机凭据清理重试。
private struct DeleteAccountSheet: View {
    let dialog: DeleteAccountDialogState
    let onSendCode: () -> Void
    let onUpdateCode: (String) -> Void
    let onDismiss: () -> Void
    let onConfirm: () -> Void

    @Environment(\.timelineColors) private var palette
    @FocusState private var codeFocused: Bool

    var body: some View {
        NavigationStack {
            Form {
                stepSection
                if let errorText {
                    Section {
                        Text(errorText)
                            .font(.system(size: 13))
                            .foregroundStyle(palette.danger)
                    }
                }
                actionSection
            }
            .navigationTitle("注销账号")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(dialog.cleanupStarted ? "稍后处理" : "取消", action: onDismiss)
                        .disabled(!dialog.canDismiss)
                }
            }
            .onChange(of: dialog.step) { step in
                if step == .verifyEmail { codeFocused = true }
            }
        }
    }

    @ViewBuilder
    private var stepSection: some View {
        switch dialog.step {
        case .confirmImpact:
            Section("永久注销说明") {
                Text(
                    "注销将永久删除该账号的云端笔记、标签、个人资料与私有头像，同时清除本机该账号的数据，包括尚未同步的笔记。此操作无法撤销。同一邮箱日后仅可重新注册为新账号。"
                )
                .font(.system(size: 14))
                .foregroundStyle(palette.ink)
                if !dialog.email.isEmpty {
                    LabeledContent("验证邮箱", value: dialog.email)
                }
            }
        case .verifyEmail:
            Section {
                HStack(spacing: 8) {
                    TextField(
                        "输入验证码",
                        text: Binding(get: { dialog.code }, set: { onUpdateCode($0) })
                    )
                    .focused($codeFocused)
                    .disabled(dialog.busy)
                    .keyboardType(.numberPad)
                    .submitLabel(.done)

                    Button("重发", action: onSendCode)
                        .disabled(!dialog.canSendCode)
                }
            } header: {
                Text("邮箱二次验证")
            } footer: {
                Text("请输入发送至\(dialog.email.isEmpty ? "绑定邮箱" : dialog.email)的验证码以确认永久注销。")
            }
        case .retryCleanup:
            Section("云端清理中断") {
                Text("账号已在服务端冻结，但云端数据或头像清理中途失败。点击下方按钮可从断点继续完成注销，无需重新验证邮箱。")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.ink)
            }
        case .localCleanupRetry:
            Section("清理本机数据") {
                Text("云端账号已注销。本机数据或登录凭据尚未清理完，请解锁设备后重试。")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.ink)
            }
        }
    }

    private var actionSection: some View {
        Section {
            if dialog.step == .confirmImpact {
                Button(action: onSendCode) {
                    buttonLabel(dialog.busy ? "发送中…" : "发送验证码", destructive: false)
                }
                .disabled(!dialog.canSendCode)
            } else {
                Button(role: .destructive, action: onConfirm) {
                    buttonLabel(primaryTitle, destructive: true)
                }
                .disabled(!dialog.canConfirmDelete)
            }
        }
    }

    @ViewBuilder
    private func buttonLabel(_ title: String, destructive: Bool) -> some View {
        HStack {
            Spacer()
            if dialog.busy {
                ProgressView().controlSize(.small)
            } else {
                Text(title)
                    .fontWeight(.medium)
                    .foregroundStyle(destructive ? palette.danger : palette.primary)
            }
            Spacer()
        }
    }

    private var primaryTitle: String {
        switch dialog.step {
        case .confirmImpact: "发送验证码"
        case .verifyEmail: "确认注销"
        case .retryCleanup: "重试清理"
        case .localCleanupRetry: "重试本机清理"
        }
    }

    private var errorText: String? {
        switch dialog.error {
        case .sendCodeFailed: "验证码发送失败，请检查网络后重试"
        case .codeInvalid: "验证码错误，请核对后重新输入"
        case .codeExpired: "验证码已过期，请点击「重发」重新获取"
        case .remoteFailed: "暂时无法确认注销进度，请重试"
        case .cleanupInterrupted: "云端清理中断，已保留断点，请点击「重试清理」"
        case .localCleanupFailed: "本机清理失败，请重试"
        case nil: nil
        }
    }
}

#Preview("注销说明 · 浅色") {
    let dialog = ProfilePreviewFixtures.shared.deleteAccountImpact().deleteAccountDialog!
    DeleteAccountSheet(
        dialog: dialog,
        onSendCode: {},
        onUpdateCode: { _ in },
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.light)
}

#Preview("注销验证码过期 · 深色") {
    let dialog = ProfilePreviewFixtures.shared.deleteAccountCodeExpired().deleteAccountDialog!
    DeleteAccountSheet(
        dialog: dialog,
        onSendCode: {},
        onUpdateCode: { _ in },
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("注销清理中断 · 浅色") {
    let dialog = ProfilePreviewFixtures.shared.deleteAccountCleanupInterrupted()
        .deleteAccountDialog!
    DeleteAccountSheet(
        dialog: dialog,
        onSendCode: {},
        onUpdateCode: { _ in },
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.light)
}
