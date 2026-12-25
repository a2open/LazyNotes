import SwiftUI
import LazyNotesShared

/// 游客笔记合并确认弹窗修饰器：使用 `.sheet` 承载确认、复核与失败重试状态，
/// 避免原生 `.alert` 点击确认后被系统立即关闭而误触发取消或丢失后续复核/重试界面。
struct GuestMergeAlertModifier: ViewModifier {
    let dialog: account.GuestMergeDialogState?
    let onDismiss: () -> Void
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
    let dialog: account.GuestMergeDialogState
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

                if dialog.reviewRequired {
                    Text("本机游客笔记数量或内容已变化，请按最新 \(dialog.noteCount) 条重新确认。")
                        .font(.system(size: 13))
                        .foregroundStyle(palette.link)
                        .fixedSize(horizontal: false, vertical: true)
                }

                if dialog.failed {
                    Text("合并写入失败，请重试。游客笔记仍保留在本机。")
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
                            dialog.merging ? palette.muted : palette.primary,
                            in: RoundedRectangle(cornerRadius: 8)
                        )
                    }
                    .disabled(dialog.merging)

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
        if dialog.failed { return "重试合并" }
        if dialog.reviewRequired { return "确认合并" }
        return "合并"
    }
}

#Preview("游客合并确认 · 浅色") {
    GuestMergeSheet(
        dialog: account.AuthPreviewFixtures.shared.guestMergeConfirm(),
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.light)
}

#Preview("游客合并复核 · 深色") {
    GuestMergeSheet(
        dialog: account.AuthPreviewFixtures.shared.guestMergeReviewRequired(),
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("游客合并失败 · 深色") {
    GuestMergeSheet(
        dialog: account.AuthPreviewFixtures.shared.guestMergeFailed(),
        onDismiss: {},
        onConfirm: {}
    )
    .preferredColorScheme(.dark)
}
