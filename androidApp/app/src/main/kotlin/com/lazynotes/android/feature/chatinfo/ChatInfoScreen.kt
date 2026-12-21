package com.lazynotes.android.feature.chatinfo

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.component.ActionRow
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.icon.SearchIcon
import com.lazynotes.android.ui.icon.TagIcon

/**
 * 聊天信息页：无独立业务 Store，仅提供「查看聊天记录」与「标签管理」两个导航入口。
 * 按 v0.2 版本范围隐藏图片、个人主页与清空入口。
 */
@Composable
internal fun ChatInfoScreen(
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTagManagement: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "聊天信息", onBack = onBack)
            Spacer(Modifier.height(12.dp))
            Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
                ActionRow(
                    title = "查看聊天记录",
                    leadingIcon = { SearchIcon(color = colors.ink) },
                    onClick = onOpenSearch,
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 53.dp),
                    color = colors.divider,
                    thickness = 0.5.dp,
                )
                ActionRow(
                    title = "标签管理",
                    leadingIcon = { TagIcon(color = colors.ink) },
                    onClick = onOpenTagManagement,
                )
            }
        }
    }
}

@Preview(name = "聊天信息 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Preview(
    name = "聊天信息 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ChatInfoScreenPreview() {
    LazyNotesTheme {
        ChatInfoScreen(
            onBack = {},
            onOpenSearch = {},
            onOpenTagManagement = {},
        )
    }
}
