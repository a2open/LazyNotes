package com.lazynotes.android.feature.tags.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.tags.NoteTagEditor
import com.lazynotes.android.ui.component.SelectableTagChip
import com.lazynotes.android.ui.layout.StateLayout
import com.lazynotes.android.ui.layout.StateLoadingView
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.tags.NoteTagEditorState
import com.lazynotes.shared.tags.TagPreviewFixtures

/**
 * 单条笔记标签编辑中的新标签输入与添加行。
 *
 * @param canEdit 是否允许输入与提交；加载中、失败或写入锁定时为 false。
 * @param onSubmit 点击“添加”按钮或软键盘完成键提交新标签的回调。
 */
@Composable
internal fun TagInputRow(
    value: String,
    canEdit: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val addEnabled = canEdit && value.isNotBlank()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = canEdit,
            singleLine = true,
            placeholder = { Text("输入新标签", color = colors.muted, fontSize = 15.sp) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.ink,
                unfocusedTextColor = colors.ink,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.divider,
                focusedContainerColor = colors.background,
                unfocusedContainerColor = colors.background,
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = onSubmit,
            enabled = addEnabled,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = Color.White,
                disabledContainerColor = colors.primary.copy(alpha = 0.4f),
                disabledContentColor = Color.White.copy(alpha = 0.8f),
            ),
            modifier = Modifier.height(OutlinedTextFieldDefaults.MinHeight),
        ) {
            Text("添加", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * 单条笔记标签编辑中的待新建与可选标签列表区域（含加载与失败占位）。
 *
 * @param canEdit 标签胶囊是否可交互。
 * @param onToggleTag 点击已有标签切换选中态的回调，参数为标签 ID。
 * @param onRemoveNewTag 点击待新建标签移除的回调，参数为待新建标签名称。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TagSelectionContent(
    state: NoteTagEditorState,
    canEdit: Boolean,
    onToggleTag: (String) -> Unit,
    onRemoveNewTag: (String) -> Unit,
    onRetryRead: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val newTags = remember(state.selectedTags) { state.selectedTags.filter { it.id == null } }
    val selectedIds =
        remember(state.selectedTags) { state.selectedTags.mapNotNull { it.id }.toSet() }

    StateLayout(
        state = state.viewState,
        modifier = Modifier.fillMaxWidth(),
        loading = {
            StateLoadingView(
                modifier = Modifier.padding(vertical = 24.dp),
                size = 24.dp,
                strokeWidth = 2.dp,
            )
        },
        failure = {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("标签加载失败", color = colors.danger, fontSize = 14.sp)
                TextButton(onClick = onRetryRead) {
                    Text("重试", color = colors.primary, fontSize = 14.sp)
                }
            }
        },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (newTags.isNotEmpty()) {
                Text("待新建标签", color = colors.muted, fontSize = 13.sp)
                // SelectableTagChip 已内置 48dp 外层触控热区，垂直间距保持 0dp 以免视觉行距过宽。
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    newTags.forEach { tag ->
                        SelectableTagChip(
                            label = "#${tag.name} ×",
                            selected = true,
                            enabled = canEdit,
                            contentDescription = "移除待新建标签 ${tag.name}",
                            onClickLabel = "移除",
                            isRemovalAction = true,
                            onClick = { onRemoveNewTag(tag.name) },
                        )
                    }
                }
            }

            Text("可选标签", color = colors.muted, fontSize = 13.sp)
            if (state.availableTags.isEmpty()) {
                Text("暂无已有标签，可在上方直接输入添加", color = colors.muted, fontSize = 14.sp)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.availableTags.forEach { tag ->
                        SelectableTagChip(
                            label = "#${tag.name}",
                            selected = tag.id in selectedIds,
                            enabled = canEdit,
                            onClick = { onToggleTag(tag.id) },
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "标签超限 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "标签超限 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorOverLimitPreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorOverLimit(),
                onToggleTag = {},
                onAddNewTag = { true },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "标签编辑面板 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "标签编辑面板 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorPopulatedPreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorPopulated(),
                onToggleTag = {},
                onAddNewTag = { true },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "非法名称 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "非法名称 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorInvalidNamePreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorInvalidName(),
                onToggleTag = {},
                onAddNewTag = { false },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "保存中 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "保存中 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorWritingPreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorWriting(),
                onToggleTag = {},
                onAddNewTag = { false },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "加载中 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "加载中 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorLoadingPreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorLoading(),
                onToggleTag = {},
                onAddNewTag = { false },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "读取失败 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "读取失败 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorReadFailedPreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorReadFailed(),
                onToggleTag = {},
                onAddNewTag = { false },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "暂无可选标签 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "暂无可选标签 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorEmptyPreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorEmpty(),
                onToggleTag = {},
                onAddNewTag = { true },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}

@Preview(name = "笔记已不存在 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "笔记已不存在 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun NoteTagEditorMissingNotePreview() {
    LazyNotesTheme {
        Surface {
            NoteTagEditor(
                state = TagPreviewFixtures.editorMissingNote(),
                onToggleTag = {},
                onAddNewTag = { false },
                onRemoveNewTag = {},
                onSave = {},
                onRetryRead = {},
                onDismiss = {},
            )
        }
    }
}
