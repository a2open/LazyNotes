package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.component.SelectableTagChip
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.search.SearchPreviewFixtures
import com.lazynotes.shared.tags.TagItem

/**
 * 全部标签底部面板纯 UI 内容：标签勾选即时生效，“完成”按钮仅负责收起面板。
 *
 * @param selected 当前已选中的标签 ID 集合。
 * @param untagged 是否已选中“未分类”筛选条件。
 * @param onToggleTag 切换指定标签选中态的回调，参数为标签 ID。
 */
@Composable
internal fun SearchTagSheetContent(
    availableTags: List<TagItem>,
    selected: Set<String>,
    untagged: Boolean,
    onToggleTag: (String) -> Unit,
    onToggleUntagged: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            Arrangement.SpaceBetween,
            Alignment.CenterVertically
        ) {
            Text("全部标签（已选 ${selected.size}）", color = colors.ink)
            TextButton(onClick = onDone) { Text("完成", color = colors.link) }
        }
        LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            item { SelectableTagChip("未分类", untagged, onClick = onToggleUntagged) }
            items(availableTags, key = { it.id }) { tag ->
                SelectableTagChip("#${tag.name}", tag.id in selected) { onToggleTag(tag.id) }
            }
        }
    }
}

@Preview(name = "全部标签 · 浅色", showBackground = true, widthDp = 390, heightDp = 300)
@Preview(
    name = "全部标签 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 300,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchTagSheetContentPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            val sample = SearchPreviewFixtures.populated()
            SearchTagSheetContent(
                sample.availableTags,
                sample.selectedIds.toSet(),
                false,
                {},
                {},
                {}
            )
        }
    }
}
