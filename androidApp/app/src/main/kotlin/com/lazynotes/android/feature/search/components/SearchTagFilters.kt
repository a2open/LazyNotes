package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.search.SearchPreviewFixtures
import com.lazynotes.shared.tags.TagItem

/**
 * 组合检索标签筛选区：快捷横栏与全部标签底部弹层共享同一份选中状态，展开状态仅在本组件内维护。
 *
 * @param availableTags 当前空间可选标签列表；为空时隐藏“全部标签”入口与横滑栏。
 * @param selectedIds 当前已选中的标签 ID 列表。
 * @param untagged 是否选中“未分类”筛选条件。
 * @param tagsFailed 标签列表读取是否失败，为 true 时展示顶部失败重试条。
 * @param onToggleTag 切换指定标签选中态的回调，参数为标签 ID。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchTagFilters(
    availableTags: List<TagItem>,
    selectedIds: List<String>,
    untagged: Boolean,
    tagsFailed: Boolean,
    onToggleTag: (String) -> Unit,
    onToggleUntagged: () -> Unit,
    onRetryRead: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var expanded by remember { mutableStateOf(false) }
    val selected = remember(selectedIds) { selectedIds.toSet() }
    val colors = LocalTimelineColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (tagsFailed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.surface)
                    .clickable(onClick = onRetryRead)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("标签加载失败，点击重试", color = colors.danger, fontSize = 13.sp)
                Text(
                    "重试",
                    color = colors.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            SearchFilterChip("未分类", untagged) {
                focusManager.clearFocus()
                onToggleUntagged()
            }
            if (availableTags.isNotEmpty()) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        expanded = true
                    }
                ) {
                    Text("全部标签（已选 ${selected.size}）", color = colors.link)
                }
            }
        }
        if (availableTags.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items(availableTags, key = { it.id }) { tag ->
                    SearchFilterChip("#${tag.name}", tag.id in selected) {
                        focusManager.clearFocus()
                        onToggleTag(tag.id)
                    }
                }
            }
        }
    }
    if (expanded) {
        ModalBottomSheet(onDismissRequest = { expanded = false }, containerColor = colors.surface) {
            SearchTagSheetContent(
                availableTags,
                selected,
                untagged,
                onToggleTag,
                onToggleUntagged
            ) {
                expanded = false
            }
        }
    }
}

@Preview(name = "标签筛选 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "标签筛选 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchTagFiltersPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            val sample = SearchPreviewFixtures.populated()
            Column {
                SearchTagFilters(sample.availableTags, sample.selectedIds, false, false, {}, {}, {})
                SearchTagFilters(emptyList(), emptyList(), true, true, {}, {}, {})
            }
        }
    }
}
