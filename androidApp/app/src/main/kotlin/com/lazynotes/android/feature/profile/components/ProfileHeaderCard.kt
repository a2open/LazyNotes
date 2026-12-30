package com.lazynotes.android.feature.profile.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.component.UserAvatar
import com.lazynotes.android.ui.icon.ChevronRightIcon
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.profile.ProfileIdentity
import com.lazynotes.shared.profile.ProfilePreviewFixtures
import com.lazynotes.shared.profile.ProfileStats

/**
 * 个人主页顶部身份与空间统计卡片：展示头像、名称、邮箱或游客说明以及实时笔记与标签数。
 *
 * @param identity 当前展示的身份资料。
 * @param stats 当前空间实时笔记与标签统计。
 * @param onRetryStats 统计读取失败时的重试回调。
 * @param onOpenProfileInfo 已登录态点击身份行进入「个人信息」页的回调；为空时身份行不可点击且不显示箭头。
 * @param modifier 外部布局修饰符。
 */
@Composable
internal fun ProfileHeaderCard(
    identity: ProfileIdentity,
    stats: ProfileStats,
    onRetryStats: () -> Unit,
    onOpenProfileInfo: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    Column(modifier = modifier.fillMaxWidth().background(colors.surface)) {
        ProfileIdentityRow(identity = identity, onClick = onOpenProfileInfo)
        HorizontalDivider(
            modifier = Modifier.padding(start = 17.dp),
            color = colors.divider,
            thickness = 0.5.dp,
        )
        ProfileStatsRow(stats, onRetryStats)
    }
}

@Composable
private fun ProfileIdentityRow(
    identity: ProfileIdentity,
    onClick: (() -> Unit)?,
) {
    val colors = LocalTimelineColors.current
    val clickableModifier = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
            .padding(horizontal = 17.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UserAvatar(
            avatarPath = identity.avatarPath,
            size = 52.dp,
            cornerRadius = 8.dp,
            contentDescription = "用户头像",
        )
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = identity.displayName,
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = identity.subtitle,
                color = colors.muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            ChevronRightIcon(color = colors.muted)
        }
    }
}

@Composable
private fun ProfileStatsRow(
    stats: ProfileStats,
    onRetry: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            stats.readFailed -> {
                Text(text = "统计读取失败", color = colors.danger, fontSize = 14.sp)
                TextButton(onClick = onRetry) {
                    Text(text = "重试", color = colors.primary, fontSize = 14.sp)
                }
            }

            stats.loading -> {
                Text(text = "统计加载中…", color = colors.muted, fontSize = 14.sp)
            }

            else -> {
                Text(text = "${stats.noteCount} 条笔记", color = colors.ink, fontSize = 14.sp)
                Text(text = "${stats.tagCount} 个标签", color = colors.ink, fontSize = 14.sp)
            }
        }
    }
}

@Preview(name = "个人主页顶卡 · 已登录浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "个人主页顶卡 · 已登录深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ProfileHeaderCardSignedInPreview() {
    val state = ProfilePreviewFixtures.signedInNamed()
    LazyNotesTheme {
        ComponentPreviewSurface {
            ProfileHeaderCard(
                identity = state.identity,
                stats = state.stats,
                onRetryStats = {},
                onOpenProfileInfo = {},
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

@Preview(name = "个人主页顶卡 · 游客浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "个人主页顶卡 · 游客深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ProfileHeaderCardGuestPreview() {
    val state = ProfilePreviewFixtures.guest()
    LazyNotesTheme {
        ComponentPreviewSurface {
            ProfileHeaderCard(
                identity = state.identity,
                stats = state.stats,
                onRetryStats = {},
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

@Preview(name = "个人主页顶卡 · 统计失败浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "个人主页顶卡 · 统计失败深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ProfileHeaderCardStatsFailedPreview() {
    val state = ProfilePreviewFixtures.statsReadFailed()
    LazyNotesTheme {
        ComponentPreviewSurface {
            ProfileHeaderCard(
                identity = state.identity,
                stats = state.stats,
                onRetryStats = {},
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}
