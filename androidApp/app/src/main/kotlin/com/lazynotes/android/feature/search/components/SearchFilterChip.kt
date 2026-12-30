package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

/** 日期与标签快捷筛选共用的单行选项，长名称省略显示。 */
@Composable
internal fun SearchFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val bg = if (selected) colors.chipBackground else colors.surface
    val fg = if (selected) colors.link else colors.ink
    val borderMod =
        if (selected) Modifier.border(1.dp, colors.link, RoundedCornerShape(7.dp)) else Modifier
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 14.sp,
            modifier = Modifier.widthIn(max = 210.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(name = "筛选项 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "筛选项 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchFilterChipPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SearchFilterChip("全部日期", true) {}
                SearchFilterChip("未分类", false) {}
            }
        }
    }
}
