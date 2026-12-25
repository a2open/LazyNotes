import SwiftUI
import LazyNotesShared

/// 认证凭据表单卡片：包含邮箱、注册验证码行及支持明暗切换的密码输入。
struct AuthCredentialsSection: View {
    let state: account.AuthState
    let actions: AuthActions

    @Environment(\.timelineColors) private var palette
    @State private var showPassword = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            labeledField(title: "邮箱") {
                TextField(
                    "name@example.com",
                    text: Binding(get: { state.email }, set: actions.onUpdateEmail)
                )
                .keyboardType(.emailAddress)
                .textContentType(.emailAddress)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .disabled(!state.inputsEnabled)
            }

            if state.mode == .Register {
                verificationCodeRow
            }

            passwordField

            if state.mode == .Register {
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
                    text: Binding(get: { state.verificationCode }, set: actions.onUpdateVerificationCode)
                )
                .keyboardType(.numberPad)
                .textContentType(.oneTimeCode)
                .disabled(!state.inputsEnabled)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(palette.background, in: RoundedRectangle(cornerRadius: 8))

                Button(state.sendCodeLabel, action: actions.onSendVerificationCode)
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(state.canSendCode ? palette.link : palette.muted)
                    .disabled(!state.canSendCode)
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
                            state.mode == .Register ? "8～60 位密码" : "请输入密码",
                            text: Binding(get: { state.password }, set: actions.onUpdatePassword)
                        )
                    } else {
                        SecureField(
                            state.mode == .Register ? "8～60 位密码" : "请输入密码",
                            text: Binding(get: { state.password }, set: actions.onUpdatePassword)
                        )
                    }
                }
                .textContentType(state.mode == .Register ? .newPassword : .password)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .disabled(!state.inputsEnabled)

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

    private func labeledField<Field: View>(title: String, @ViewBuilder field: () -> Field) -> some View {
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
    let avatarPath: String?
    let nicknameTooLong: Bool
    let enabled: Bool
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
                    text: Binding(get: { nickname }, set: onUpdateNickname)
                )
                .disabled(!enabled)
                .padding(.horizontal, 12)
                .padding(.vertical, 11)
                .background(palette.background, in: RoundedRectangle(cornerRadius: 8))
                .overlay(
                    RoundedRectangle(cornerRadius: 8)
                        .stroke(nicknameTooLong ? palette.danger : .clear, lineWidth: 1)
                )

                if nicknameTooLong {
                    Text("昵称最多 \(profile.NICKNAME_LIMIT) 字")
                        .font(.system(size: 12))
                        .foregroundStyle(palette.danger)
                }
            }
        }
        .padding(16)
        .background(palette.surface)
    }
}
