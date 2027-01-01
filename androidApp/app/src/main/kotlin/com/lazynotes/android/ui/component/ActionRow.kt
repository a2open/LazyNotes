package com.lazynotes.android.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.icon.ChevronRightIcon
import com.lazynotes.android.ui.icon.SearchIcon
import com.lazynotes.android.ui.icon.TagIcon

/**
 * 整行可点击的设置或导航入口。
 *
 * @param title 左侧主标题，超长时单行省略。
 * @param trailingText 为 null 时不预留右侧文案的间距。
 * @param destructive 仅将标题改为警示色。
 * @param enabled 禁用时整行半透明且不可点击。
 * @param leadingIcon 为 null 时不预留左侧图标的间距。
 */
@Composable
internal fun ActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    showChevron: Boolean = true,
    destructive: Boolean = false,
    enabled: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = LocalTimelineColors.current
    val titleColor = if (destructive) colors.danger else colors.ink
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 17.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                leadingIcon()
            }
            Spacer(Modifier.width(14.dp))
        }
        Text(
            text = title,
            color = titleColor,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingText != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                text = trailingText,
                color = colors.muted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (showChevron) {
            Spacer(Modifier.width(8.dp))
            ChevronRightIcon(color = colors.muted)
        }
    }
}

@Preview(name = "通用入口行 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "通用入口行 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun ActionRowPreview() {
    LazyNotesTheme {
        val colors = LocalTimelineColors.current
        ComponentPreviewSurface {
            Column(modifier = Modifier.padding(vertical = 12.dp)) {
                ActionRow(
                    title = "查看聊天记录",
                    leadingIcon = { SearchIcon(color = colors.ink) },
                    onClick = {},
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 53.dp),
                    color = colors.divider,
                    thickness = 0.5.dp,
                )
                ActionRow(
                    title = "标签管理",
                    trailingText = "12",
                    leadingIcon = { TagIcon(color = colors.ink) },
                    onClick = {},
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 17.dp),
                    color = colors.divider,
                    thickness = 0.5.dp,
                )
                ActionRow(
                    title = "手动同步",
                    trailingText = "已同步",
                    onClick = {},
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 17.dp),
                    color = colors.divider,
                    thickness = 0.5.dp,
                )
                ActionRow(
                    title = "注销账号",
                    destructive = true,
                    showChevron = false,
                    onClick = {},
                )
            }
        }
    }
}
