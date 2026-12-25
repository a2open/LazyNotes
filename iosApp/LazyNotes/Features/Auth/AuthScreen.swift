import SwiftUI
import LazyNotesShared

/// 登录与注册纯展示视图：不依赖 ViewModel 或数据库，便于 SwiftUI `#Preview` 覆盖双主题与关键状态。
struct AuthScreen: View {
    let state: account.AuthState
    let actions: AuthActions

    @Environment(\.timelineColors) private var palette
    @FocusState private var focusedField: AuthInputField?

    init(
        state: account.AuthState,
        actions: AuthActions = AuthActions()
    ) {
        self.state = state
        self.actions = actions
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                AuthCredentialsSection(
                    mode: state.mode,
                    email: state.email,
                    password: state.password,
                    verificationCode: state.verificationCode,
                    sendCodeLabel: state.sendCodeLabel,
                    canSendCode: state.canSendCode,
                    canSubmit: state.canSubmit,
                    inputsEnabled: state.inputsEnabled,
                    focusedField: $focusedField,
                    onUpdateEmail: actions.onUpdateEmail,
                    onUpdatePassword: actions.onUpdatePassword,
                    onUpdateVerificationCode: actions.onUpdateVerificationCode,
                    onSendVerificationCode: {
                        focusedField = nil
                        actions.onSendVerificationCode()
                    },
                    onSubmit: {
                        focusedField = nil
                        actions.onSubmit()
                    }
                )
                    .padding(.top, 12)

                if state.mode == .Register {
                    AuthOptionalProfileSection(
                        nickname: state.nickname,
                        avatarPath: state.avatarPath,
                        nicknameTooLong: state.nicknameTooLong,
                        enabled: state.inputsEnabled,
                        focusedField: $focusedField,
                        onPickAvatar: {
                            focusedField = nil
                            actions.onPickAvatar()
                        },
                        onClearAvatar: actions.onClearAvatar,
                        onUpdateNickname: actions.onUpdateNickname
                    )
                    .padding(.top, 12)
                }

                if let reason = state.error {
                    Text(failureMessage(reason))
                        .font(.system(size: 13))
                        .foregroundStyle(palette.danger)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 16)
                        .padding(.top, 10)
                }

                Button(action: {
                    focusedField = nil
                    actions.onSubmit()
                }) {
                    Text(state.submitLabel)
                        .font(.system(size: 16, weight: .medium))
                        .foregroundStyle(state.canSubmit ? palette.surface : palette.muted)
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .background(
                            state.canSubmit ? palette.primary : palette.divider,
                            in: RoundedRectangle(cornerRadius: 8)
                        )
                }
                .disabled(!state.canSubmit)
                .padding(.horizontal, 16)
                .padding(.top, 20)

                Button(
                    state.mode == .Login ? "注册新账号" : "已有账号，去登录",
                    action: {
                        focusedField = nil
                        actions.onSwitchMode()
                    }
                )
                .font(.system(size: 14))
                .foregroundStyle(!state.submitting ? palette.link : palette.muted)
                .disabled(state.submitting)
                .padding(.top, 14)
                .padding(.bottom, 24)
            }
            .contentShape(Rectangle())
            .onTapGesture { focusedField = nil }
        }
        .scrollDismissesKeyboard(.interactively)
        .background(palette.background.ignoresSafeArea())
        .appNavigationBar(title: state.title)
    }

    private func failureMessage(_ reason: account.AuthFailureReason) -> String {
        switch reason {
        case .InvalidEmail: "请输入有效的邮箱地址"
        case .InvalidCredentials: "邮箱或密码不正确，请核对后重试"
        case .EmailAlreadyRegistered: "该邮箱已注册，请直接登录"
        case .InvalidVerificationCode: "验证码不正确或尚未获取"
        case .VerificationExpired: "验证码已过期，请重新发送"
        case .WeakPassword: "密码需 8～60 位，至少包含大写字母、小写字母、数字或符号中的两种"
        case .RateLimited: "操作过于频繁或触发安全校验，请稍后再试"
        case .AccountRejected: "该账号当前不可用，请重新验证或更换账号"
        case .StorageError: "本机安全存储不可用，请确认设备已解锁后重试"
        case .ServiceUnavailable: "网络或服务暂时不可用，请稍后重试"
        }
    }
}

#Preview("登录 · 浅色") {
    NavigationStack {
        AuthScreen(state: account.AuthPreviewFixtures.shared.loginFilled())
    }
    .preferredColorScheme(.light)
}

#Preview("登录报错 · 深色") {
    NavigationStack {
        AuthScreen(state: account.AuthPreviewFixtures.shared.loginInvalidCredentials())
    }
    .preferredColorScheme(.dark)
}

#Preview("注册 · 浅色") {
    NavigationStack {
        AuthScreen(state: account.AuthPreviewFixtures.shared.registerCodeSent())
    }
    .preferredColorScheme(.light)
}

#Preview("注册昵称超限 · 深色") {
    NavigationStack {
        AuthScreen(state: account.AuthPreviewFixtures.shared.registerNicknameTooLong())
    }
    .preferredColorScheme(.dark)
}
