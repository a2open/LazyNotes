package com.lazynotes.android.feature.tags

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.tags.components.TagDeleteDialogCard
import com.lazynotes.android.feature.tags.components.TagDialogHost
import com.lazynotes.android.feature.tags.components.TagRenameDialogCard
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.layout.ReadErrorBanner
import com.lazynotes.android.ui.layout.StateEmptyView
import com.lazynotes.android.ui.layout.StateLayout
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.tags.TagDialogKind
import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.tags.TagManagementState
import com.lazynotes.shared.tags.TagPreviewFixtures

/**
 * 标签管理纯展示页面：展示标签名称与关联笔记数，支持点击预选检索、重命名与删除确认。
 *
 * @param onSelectTag 点击标签主区域进入该标签检索页的回调，参数为标签 ID。
 * @param onRequestRename 点击某行“重命名”打开弹窗的回调，参数为标签 ID。
 * @param onRequestDelete 点击某行“删除”打开确认弹窗的回调，参数为标签 ID。
 */
@Composable
internal fun TagManagementScreen(
    state: TagManagementState,
    onBack: () -> Unit = {},
    onSelectTag: (String) -> Unit = {},
    onRequestRename: (String) -> Unit = {},
    onUpdateRenameInput: (String) -> Unit = {},
    onRequestDelete: (String) -> Unit = {},
    onDismissDialog: () -> Unit = {},
    onConfirmRename: () -> Unit = {},
    onConfirmDelete: () -> Unit = {},
    onRetryRead: () -> Unit = {},
) {
    val colors = LocalTimelineColors.current
    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "标签管理", onBack = onBack)
            if (state.showReadErrorBanner) {
                ReadErrorBanner(onRetry = onRetryRead)
            }
            StateLayout(
                state = state.viewState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onRetry = onRetryRead,
                empty = {
                    StateEmptyView(
                        title = "暂无标签",
                        description = "发送时输入 #标签 即可创建",
                    )
                },
            ) {
                TagManagementList(
                    tags = state.tags,
                    enabled = !state.writing,
                    onSelectTag = onSelectTag,
                    onRequestRename = onRequestRename,
                    onRequestDelete = onRequestDelete,
                )
            }
        }
    }

    state.dialog?.let { dialog ->
        TagDialogHost(canDismiss = !state.writing, onDismiss = onDismissDialog) {
            when (dialog.kind) {
                TagDialogKind.Rename -> TagRenameDialogCard(
                    dialog = dialog,
                    state = state,
                    onUpdateRenameInput = onUpdateRenameInput,
                    onDismiss = onDismissDialog,
                    onConfirm = onConfirmRename,
                    onRetryRead = onRetryRead,
                )

                TagDialogKind.Delete -> TagDeleteDialogCard(
                    tag = dialog.tag,
                    state = state,
                    onDismiss = onDismissDialog,
                    onConfirm = onConfirmDelete,
                    onRetryRead = onRetryRead,
                )
            }
        }
    }
}

@Composable
private fun TagManagementList(
    tags: List<TagItem>,
    enabled: Boolean,
    onSelectTag: (String) -> Unit,
    onRequestRename: (String) -> Unit,
    onRequestDelete: (String) -> Unit,
) {
    val colors = LocalTimelineColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(top = 12.dp),
    ) {
        itemsIndexed(items = tags, key = { _, tag -> tag.id }) { index, tag ->
            TagManagementRow(
                tag = tag,
                enabled = enabled,
                onSelect = { onSelectTag(tag.id) },
                onRename = { onRequestRename(tag.id) },
                onDelete = { onRequestDelete(tag.id) },
            )
            if (index < tags.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 16.dp),
                    color = colors.divider,
                    thickness = 0.5.dp,
                )
            }
        }
    }
}

@Composable
private fun TagManagementRow(
    tag: TagItem,
    enabled: Boolean,
    onSelect: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onSelect)
                .padding(vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = "#${tag.name}", color = colors.ink, fontSize = 16.sp)
            Text(text = "${tag.count} 条笔记", color = colors.muted, fontSize = 13.sp)
        }
        TextButton(onClick = onRename, enabled = enabled) {
            Text("重命名", color = colors.link, fontSize = 14.sp)
        }
        TextButton(onClick = onDelete, enabled = enabled) {
            Text("删除", color = colors.danger, fontSize = 14.sp)
        }
    }
}

@Composable
private fun TagManagementPreviewHost(state: TagManagementState, darkTheme: Boolean) {
    LazyNotesTheme(darkTheme = darkTheme) {
        TagManagementScreen(state = state)
    }
}

@Preview(name = "标签管理列表 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TagManagementPopulatedLightPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementPopulated(), darkTheme = false)

@Preview(
    name = "标签管理列表 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun TagManagementPopulatedDarkPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementPopulated(), darkTheme = true)

@Preview(name = "标签管理空态 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TagManagementEmptyPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementEmpty(), darkTheme = false)

@Preview(name = "标签读取失败 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TagManagementReadFailedPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementReadFailed(), darkTheme = false)
