import LazyNotesShared
import SwiftUI

/// 登录与注册表单输入框焦点标识，供跨区块切换焦点及轻点空白收起键盘。
enum AuthInputField: Hashable {
    case email
    case verificationCode
    case password
    case nickname
}

/// 认证凭据表单卡片：包含邮箱、注册验证码行及支持明暗切换的密码输入。
/// 仅接收凭据区块自身所需的字段与回调，避免可选昵称/头像变化触发本视图刷新。
struct AuthCredentialsSection: View {
    let mode: AuthMode
    let email: String
    let password: String
    let verificationCode: String
    /// 获取/重发验证码按钮文案（含倒计时状态）。
    let sendCodeLabel: String
    let canSendCode: Bool
    /// 当前表单是否满足提交条件（供登录态键盘回车直接提交）。
    let canSubmit: Bool
    /// 输入框是否可编辑；提交中为 `false`。
    let inputsEnabled: Bool
    /// 与父页面共享的输入框焦点绑定，用于跨区块跳转及收起键盘。
    let focusedField: FocusState<AuthInputField?>.Binding
    let onUpdateEmail: (String) -> Void
    let onUpdatePassword: (String) -> Void
    let onUpdateVerificationCode: (String) -> Void
    let onSendVerificationCode: () -> Void
    /// 键盘完成提交登录表单回调。
    let onSubmit: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var showPassword = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            labeledField(title: "邮箱") {
                TextField(
                    "name@example.com",
                    text: Binding(get: { email }, set: { onUpdateEmail($0) })
                )
                .keyboardType(.emailAddress)
                .textContentType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.next)
                .focused(focusedField, equals: .email)
                .onSubmit {
                    focusedField.wrappedValue = mode == .register ? .verificationCode : .password
                }
                .disabled(!inputsEnabled)
            }

            if mode == .register {
                verificationCodeRow
            }

            passwordField

            if mode == .register {
                Text("密码需 8～60 位，至少包含大写字母、小写字母、数字或符号中的两种。")
                    .font(.system(size: 12))
                    .foregroundStyle(palette.muted)
            }
        }
        .padding(16)
        .background(palette.surface)
    }

    private var verificationCodeRow: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("验证码")
                .font(.system(size: 13))
                .foregroundStyle(palette.muted)
            HStack(spacing: 8) {
                TextField(
                    "邮箱验证码",
                    text: Binding(get: { verificationCode }, set: { onUpdateVerificationCode($0) })
                )
                .keyboardType(.numberPad)
                .textContentType(.oneTimeCode)
                .focused(focusedField, equals: .verificationCode)
                .disabled(!inputsEnabled)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(palette.background, in: RoundedRectangle(cornerRadius: 8))

                Button(sendCodeLabel, action: onSendVerificationCode)
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(canSendCode ? palette.link : palette.muted)
                    .disabled(!canSendCode)
            }
        }
    }

    private var passwordField: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("密码")
                .font(.system(size: 13))
                .foregroundStyle(palette.muted)
            HStack(spacing: 8) {
                Group {
                    if showPassword {
                        TextField(
                            mode == .register ? "8～60 位密码" : "请输入密码",
                            text: Binding(get: { password }, set: { onUpdatePassword($0) })
                        )
                    } else {
                        SecureField(
                            mode == .register ? "8～60 位密码" : "请输入密码",
                            text: Binding(get: { password }, set: { onUpdatePassword($0) })
                        )
                    }
                }
                .textContentType(mode == .register ? .newPassword : .password)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(mode == .login ? .done : .next)
                .focused(focusedField, equals: .password)
                .onSubmit {
                    if mode == .login {
                        focusedField.wrappedValue = nil
                        if canSubmit { onSubmit() }
                    } else {
                        focusedField.wrappedValue = .nickname
                    }
                }
                .disabled(!inputsEnabled)

                Button(showPassword ? "隐藏" : "显示") {
                    showPassword.toggle()
                }
                .font(.system(size: 13))
                .foregroundStyle(palette.link)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 11)
            .background(palette.background, in: RoundedRectangle(cornerRadius: 8))
        }
    }

    private func labeledField<Field: View>(
        title: String,
        @ViewBuilder field: () -> Field
    ) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(title)
                .font(.system(size: 13))
                .foregroundStyle(palette.muted)
            field()
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(palette.background, in: RoundedRectangle(cornerRadius: 8))
        }
    }
}

/// 注册可选个人资料卡片：允许跳过头像与昵称，或提前填写并在注册成功后自动发布。
struct AuthOptionalProfileSection: View {
    let nickname: String
    /// 已选本地头像路径；为 `nil` 时展示默认人像占位图，辅助标签为「待设置头像」。
    let avatarPath: String?
    /// 昵称是否超出长度上限，为 `true` 时标红边框并提示字数限制。
    let nicknameTooLong: Bool
    /// 头像选择与昵称输入是否可交互。
    let enabled: Bool
    /// 与父页面共享的输入框焦点绑定。
    let focusedField: FocusState<AuthInputField?>.Binding
    let onPickAvatar: () -> Void
    let onClearAvatar: () -> Void
    let onUpdateNickname: (String) -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack(spacing: 12) {
                UserAvatar(avatarPath: avatarPath, size: 44, cornerRadius: 8)
                    .accessibilityLabel("待设置头像")
                Text("头像（可跳过）")
                    .font(.system(size: 15))
                    .foregroundStyle(palette.ink)
                Spacer()
                if avatarPath != nil {
                    Button("移除", action: onClearAvatar)
                        .font(.system(size: 13))
                        .foregroundStyle(palette.muted)
                        .disabled(!enabled)
                }
                Button(avatarPath != nil ? "更换" : "选择", action: onPickAvatar)
                    .font(.system(size: 13))
                    .foregroundStyle(enabled ? palette.link : palette.muted)
                    .disabled(!enabled)
            }

            Rectangle()
                .fill(palette.divider)
                .frame(height: 0.5)

            VStack(alignment: .leading, spacing: 6) {
                Text("昵称（可跳过）")
                    .font(.system(size: 13))
                    .foregroundStyle(palette.muted)
                TextField(
                    "默认显示「懒人」",
                    text: Binding(get: { nickname }, set: { onUpdateNickname($0) })
                )
                .submitLabel(.done)
                .focused(focusedField, equals: .nickname)
                .onSubmit { focusedField.wrappedValue = nil }
                .disabled(!enabled)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(palette.background, in: RoundedRectangle(cornerRadius: 8))
                .overlay(
                    RoundedRectangle(cornerRadius: 8)
                        .stroke(nicknameTooLong ? palette.danger : .clear, lineWidth: 1)
                )

                if nicknameTooLong {
                    Text("昵称最多 \(ProfileStateKt.NICKNAME_LIMIT) 字")
                        .font(.system(size: 12))
                        .foregroundStyle(palette.danger)
                }
            }
        }
        .padding(16)
        .background(palette.surface)
    }
}
