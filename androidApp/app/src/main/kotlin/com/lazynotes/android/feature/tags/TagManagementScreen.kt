package com.lazynotes.android.feature.tags

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.layout.ReadErrorBanner
import com.lazynotes.android.ui.layout.StateEmptyView
import com.lazynotes.android.ui.layout.StateLayout
import com.lazynotes.shared.tags.TagDialogKind
import com.lazynotes.shared.tags.TagError
import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.tags.TagManagementDialog
import com.lazynotes.shared.tags.TagManagementState
import com.lazynotes.shared.tags.TagPreviewFixtures

/** 标签管理纯展示页面：展示标签名称与关联笔记数，支持点击预选检索、重命名与删除确认。 */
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

/** 重命名标签纯 UI 卡片，脱离 Dialog 窗口便于独立预览。 */
@Composable
private fun TagRenameDialogCard(
    dialog: TagManagementDialog,
    state: TagManagementState,
    onUpdateRenameInput: (String) -> Unit = {},
    onDismiss: () -> Unit = {},
    onConfirm: () -> Unit = {},
    onRetryRead: () -> Unit = {},
) {
    val colors = LocalTimelineColors.current
    TagDialogCard(
        title = "重命名标签",
        confirmText = "保存",
        confirmColor = colors.primary,
        canDismiss = !state.writing,
        canConfirm = state.canConfirm,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.readFailed) ReadErrorBanner(onRetry = onRetryRead)
            OutlinedTextField(
                value = dialog.renameInput,
                onValueChange = onUpdateRenameInput,
                enabled = !state.writing,
                singleLine = true,
                placeholder = { Text("请输入新标签名", color = colors.muted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.ink,
                    unfocusedTextColor = colors.ink,
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.divider,
                    focusedContainerColor = colors.background,
                    unfocusedContainerColor = colors.background,
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            val errorText = when (state.error) {
                TagError.NameConflict -> "已存在同名标签，请换一个名称"
                TagError.InvalidName -> "标签不能为空，且不能包含空格、# 或标点符号"
                TagError.WriteFailed -> "保存失败，请重试"
                else -> null
            }
            if (errorText != null) {
                Text(text = errorText, color = colors.danger, fontSize = 13.sp)
            }
        }
    }
}

/** 删除标签确认纯 UI 卡片，脱离 Dialog 窗口便于独立预览。 */
@Composable
private fun TagDeleteDialogCard(
    tag: TagItem,
    state: TagManagementState,
    onDismiss: () -> Unit = {},
    onConfirm: () -> Unit = {},
    onRetryRead: () -> Unit = {},
) {
    val colors = LocalTimelineColors.current
    TagDialogCard(
        title = "删除标签",
        confirmText = "删除",
        confirmColor = colors.danger,
        canDismiss = !state.writing,
        canConfirm = state.canConfirm,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.readFailed) ReadErrorBanner(onRetry = onRetryRead)
            Text(
                text = "移除 #${tag.name}？将从 ${tag.count} 条笔记中移除该标签，所有关联笔记的正文均会保留。",
                color = colors.ink,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )
            if (state.error == TagError.CountChanged) {
                Text(
                    text = "关联笔记数已更新为 ${tag.count} 条，请再次确认删除。",
                    color = colors.danger,
                    fontSize = 13.sp,
                )
            } else if (state.error == TagError.WriteFailed) {
                Text(text = "删除失败，请重试", color = colors.danger, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun TagDialogHost(
    canDismiss: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = canDismiss,
        ),
        content = content,
    )
}

@Composable
private fun TagDialogCard(
    title: String,
    confirmText: String,
    confirmColor: Color,
    canDismiss: Boolean,
    canConfirm: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 320.dp),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        contentColor = colors.ink,
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            content()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss, enabled = canDismiss) {
                    Text("取消", color = colors.muted)
                }
                TextButton(onClick = onConfirm, enabled = canConfirm) {
                    Text(
                        text = confirmText,
                        color = if (canConfirm) confirmColor else colors.muted,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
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

@Preview(name = "标签管理列表 · 深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TagManagementPopulatedDarkPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementPopulated(), darkTheme = true)

@Preview(name = "标签管理空态 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TagManagementEmptyPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementEmpty(), darkTheme = false)

@Composable
private fun TagDialogPreviewHost(content: @Composable () -> Unit) {
    LazyNotesTheme {
        Box(
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.38f))
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Preview(name = "重命名冲突弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "重命名冲突弹窗 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TagRenameDialogConflictPreview() {
    val state = TagPreviewFixtures.managementRenameConflict()
    val dialog = requireNotNull(state.dialog)
    TagDialogPreviewHost {
        TagRenameDialogCard(
            dialog = dialog,
            state = state,
        )
    }
}

@Preview(name = "删除标签弹窗 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "删除标签弹窗 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TagDeleteDialogPreview() {
    val state = TagPreviewFixtures.managementDeleteConfirmation()
    val tag = requireNotNull(state.dialog?.tag)
    TagDialogPreviewHost {
        TagDeleteDialogCard(
            tag = tag,
            state = state,
        )
    }
}

@Preview(name = "标签读取失败 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TagManagementReadFailedPreview() =
    TagManagementPreviewHost(TagPreviewFixtures.managementReadFailed(), darkTheme = false)
