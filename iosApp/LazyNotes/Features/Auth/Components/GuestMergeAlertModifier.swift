import LazyNotesShared
import SwiftUI

/// 游客笔记合并确认弹窗修饰器：使用 `.sheet` 承载确认与失败重试状态，
/// 避免原生 `.alert` 点击确认后被系统立即关闭而误触发取消或丢失后续重试界面。
struct GuestMergeAlertModifier: ViewModifier {
    /// 当前待确认的游客合并弹窗状态；为 `nil` 时不展示弹层。
    let dialog: GuestMergeDialogState?
    let onDismiss: () -> Void
    /// 点击「合并」或失败后「重试合并」时的回调。
    let onConfirm: () -> Void

    func body(content: Content) -> some View {
        content.sheet(isPresented: isPresented) {
            if let dialog {
                GuestMergeSheet(
                    dialog: dialog,
                    onDismiss: onDismiss,
                    onConfirm: onConfirm
                )
                .interactiveDismissDisabled(!dialog.canDismiss)
                .presentationDetents([.height(300), .medium])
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

private struct GuestMergeSheet: View {
    let dialog: GuestMergeDialogState
    let onDismiss: () -> Void
    let onConfirm: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 16) {
                Text(baseMessage)
                    .font(.system(size: 15))
                    .foregroundStyle(palette.ink)
                    .fixedSize(horizontal: false, vertical: true)

                if dialog.failed {
                    Text(
                        dialog.needsCorrection
                            ? "游客笔记已保留。请选择「暂不合并」，退出账号检查正文和标签，修正后重新登录。"
                            : "合并写入失败，请重试。游客笔记仍保留在本机。"
                    )
                    .font(.system(size: 13))
                    .foregroundStyle(palette.danger)
                    .fixedSize(horizontal: false, vertical: true)
                }

                Spacer(minLength: 8)

                VStack(spacing: 10) {
                    Button(action: onConfirm) {
                        HStack(spacing: 8) {
                            if dialog.merging {
                                ProgressView()
                                    .controlSize(.small)
                                    .tint(palette.surface)
                            }
                            Text(confirmTitle)
                                .font(.system(size: 16, weight: .medium))
                        }
                        .foregroundStyle(palette.surface)
                        .frame(maxWidth: .infinity)
                        .frame(height: 46)
                        .background(
                            dialog.canConfirm ? palette.primary : palette.muted,
                            in: RoundedRectangle(cornerRadius: 8)
                        )
                    }
                    .disabled(!dialog.canConfirm)

                    Button("暂不合并", role: .cancel, action: onDismiss)
                        .font(.system(size: 15))
                        .foregroundStyle(dialog.canDismiss ? palette.muted : palette.divider)
                        .frame(maxWidth: .infinity)
                        .frame(height: 40)
                        .disabled(!dialog.canDismiss)
                }
            }
            .padding(20)
            .background(palette.surface.ignoresSafeArea())
            .navigationTitle("合并游客笔记？")
            .navigationBarTitleDisplayMode(.inline)
        }
    }

    private var baseMessage: String {
        "将本机的 \(dialog.noteCount) 条游客笔记合并到 \(dialog.email)？选择「暂不合并」后数据仍保留在本机游客空间，退出账号后可继续查看。"
    }

    private var confirmTitle: String {
        if dialog.merging { return "合并中…" }
        if dialog.failed && !dialog.needsCorrection { return "重试合并" }
        return "合并"
    }
}

#Preview("游客合并确认 · 浅色") {
    GuestMergeSheet(
        dialog: AuthPreviewFixtures.shared.guestMergeConfirm(),
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.light)
}

#Preview("游客笔记待修正 · 浅色") {
    GuestMergeSheet(
        dialog: AuthPreviewFixtures.shared.guestMergeInvalidInput(),
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.light)
}

#Preview("游客合并失败 · 深色") {
    GuestMergeSheet(
        dialog: AuthPreviewFixtures.shared.guestMergeFailed(),
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.dark)
}
