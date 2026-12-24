import SwiftUI
import LazyNotesShared

/// 个人主页顶部身份与空间统计卡片：展示头像、名称、邮箱或游客说明以及实时笔记与标签数。
struct ProfileHeaderCard: View {
    let identity: profile.ProfileIdentity
    let stats: profile.ProfileStats
    let onRetryStats: () -> Void

    @Environment(\.timelineColors) private var palette

    var body: some View {
        VStack(spacing: 0) {
            ProfileIdentityRow(identity: identity)

            Rectangle()
                .fill(palette.divider)
                .frame(height: 0.5)
                .padding(.leading, 17)

            ProfileStatsRow(stats: stats, onRetry: onRetryStats)
        }
        .background(palette.surface)
    }
}

private struct ProfileIdentityRow: View {
    let identity: profile.ProfileIdentity
    @Environment(\.timelineColors) private var palette

    var body: some View {
        HStack(spacing: 14) {
            UserAvatar(avatarPath: identity.avatarPath, size: 52, cornerRadius: 8)
                .accessibilityLabel("用户头像")
            VStack(alignment: .leading, spacing: 3) {
                Text(identity.displayName)
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(palette.ink)
                    .lineLimit(1)
                Text(identity.subtitle)
                    .font(.system(size: 13))
                    .foregroundStyle(palette.muted)
                    .lineLimit(1)
            }
            Spacer(minLength: 0)
        }
        .padding(.horizontal, 17)
        .padding(.vertical, 16)
    }
}

private struct ProfileStatsRow: View {
    let stats: profile.ProfileStats
    let onRetry: () -> Void
    @Environment(\.timelineColors) private var palette

    var body: some View {
        HStack {
            if stats.readFailed {
                Text("统计读取失败")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.danger)
                Spacer()
                Button("重试", action: onRetry)
                    .font(.system(size: 14, weight: .medium))
                    .foregroundStyle(palette.primary)
            } else if stats.loading {
                Text("统计加载中…")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.muted)
                Spacer()
            } else {
                Text("\(stats.noteCount) 条笔记")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.ink)
                Spacer()
                Text("\(stats.tagCount) 个标签")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.ink)
            }
        }
        .padding(.horizontal, 17)
        .padding(.vertical, 12)
    }
}

#Preview("顶卡 · 已登录浅色") {
    let state = profile.ProfilePreviewFixtures.shared.signedInNamed()
    ProfileHeaderCard(
        identity: state.identity,
        stats: state.stats,
        onRetryStats: {}
    )
    .padding(.vertical, 12)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("顶卡 · 统计失败深色") {
    let state = profile.ProfilePreviewFixtures.shared.statsReadFailed()
    ProfileHeaderCard(
        identity: state.identity,
        stats: state.stats,
        onRetryStats: {}
    )
    .padding(.vertical, 12)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}
