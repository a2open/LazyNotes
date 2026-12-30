package com.lazynotes.android.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.icon.BackArrowIcon

/**
 * 二级页面统一顶栏：左侧返回按钮、居中标题、右侧可选操作区。
 *
 * @param title 居中标题，两侧预留操作区宽度，超长时单行省略。
 * @param onBack 左侧返回按钮点击回调。
 * @param trailing 右侧横向操作槽位，默认空。
 */
@Composable
internal fun PageTopBar(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val colors = LocalTimelineColors.current
    Column(modifier = Modifier.fillMaxWidth().background(colors.bar).statusBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 6.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack)
                    .semantics { contentDescription = "返回" },
                contentAlignment = Alignment.Center,
            ) {
                BackArrowIcon(color = colors.ink)
            }
            Text(
                text = title,
                color = colors.ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 64.dp),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
                content = trailing,
            )
        }
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
    }
}

@Preview(name = "二级顶栏 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "二级顶栏 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun PageTopBarPreview() {
    LazyNotesTheme {
        PageTopBar(title = "查看聊天记录", onBack = {}) {
            Text(
                text = "重置",
                color = LocalTimelineColors.current.link,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
    }
}
