package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.component.SelectableTagChip
import com.lazynotes.android.ui.layout.StateLayout
import com.lazynotes.android.ui.layout.StateLoadingView
import com.lazynotes.shared.tags.NoteTagEditorState
import com.lazynotes.shared.tags.TagError
import com.lazynotes.shared.tags.TagPreviewFixtures
import kotlinx.coroutines.launch

/**
 * 单条笔记标签编辑宿主：只需传入 [noteId]，通过 [NoteTagEditorViewModel] 跨配置变更保留会话，
 * 关闭时释放底层 Store，不影响首页草稿。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NoteTagEditorSheet(
    noteId: String,
    onDismiss: () -> Unit,
    editorViewModel: NoteTagEditorViewModel = viewModel(),
) {
    val latestOnDismiss by rememberUpdatedState(onDismiss)

    LaunchedEffect(noteId) {
        editorViewModel.open(noteId)
    }

    val state by editorViewModel.state.collectAsStateWithLifecycle()
    val currentState = state ?: return
    val scope = rememberCoroutineScope()

    fun closeAndDismiss() {
        editorViewModel.closeSession()
        latestOnDismiss()
    }

    // 回调直接读取最新写入状态，保存期间禁止下滑关闭。
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { target -> target != SheetValue.Hidden || editorViewModel.state.value?.writing != true },
    )

    suspend fun dismiss() {
        // 退场动画结束后再释放会话，避免内容提前消失。
        sheetState.hide()
        if (!sheetState.isVisible) closeAndDismiss()
    }

    LaunchedEffect(currentState.saved) {
        if (currentState.saved) dismiss()
    }

    // 仅在向下隐藏的动画中锁定交互，初始隐藏和手指拖动时不打断手势。
    val hiding = sheetState.isAnimationRunning && sheetState.targetValue == SheetValue.Hidden
    val locked = currentState.writing || currentState.saved || hiding
    ModalBottomSheet(
        sheetState = sheetState,
        sheetGesturesEnabled = !locked,
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = !locked),
        onDismissRequest = { if (editorViewModel.state.value?.writing == false) closeAndDismiss() },
        containerColor = LocalTimelineColors.current.surface,
        dragHandle = null,
    ) {
        NoteTagEditor(
            state = currentState,
            onToggleTag = editorViewModel::toggleTag,
            onAddNewTag = editorViewModel::addNewTag,
            onRemoveNewTag = editorViewModel::removeNewTag,
            onSave = { if (sheetState.targetValue != SheetValue.Hidden) editorViewModel.save() },
            onRetryRead = editorViewModel::retryRead,
            onDismiss = {
                if (sheetState.targetValue != SheetValue.Hidden) scope.launch { dismiss() }
            },
            locked = locked,
        )
    }
}

/** 单条笔记标签编辑纯 UI 面板：支持勾选已有标签、新建标签、移除未保存标签与失败重试。 */
@Composable
internal fun NoteTagEditor(
    state: NoteTagEditorState,
    onToggleTag: (String) -> Unit,
    onAddNewTag: (String) -> Boolean,
    onRemoveNewTag: (String) -> Unit,
    onSave: () -> Unit,
    onRetryRead: () -> Unit,
    onDismiss: () -> Unit,
    locked: Boolean = state.writing || state.saved,
) {
    val colors = LocalTimelineColors.current
    var newTagName by rememberSaveable { mutableStateOf("") }
    val canEdit = !state.loading && !state.readFailed && !locked && state.error != TagError.MissingNote

    fun submitNewTag() {
        if (!canEdit || newTagName.isBlank()) return
        // 直接根据同步返回值清空，避免切换其他标签清除错误时误删正在编辑的文本。
        if (onAddNewTag(newTagName)) {
            newTagName = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .imePadding()
            .navigationBarsPadding(),
    ) {
        EditorHeader(
            locked = locked,
            canSave = canEdit && !state.tooManyTags,
            onDismiss = onDismiss,
            onSave = onSave,
        )
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TagInputRow(
                value = newTagName,
                canEdit = canEdit,
                onValueChange = { newTagName = it },
                onSubmit = ::submitNewTag,
            )

            if (!state.loading && !state.readFailed) {
                val hint = if (state.tooManyTags) "，请移除多余标签" else ""
                Text(
                    text = "已选标签 ${state.selectedTags.size}/${state.tagLimit}$hint",
                    color = if (state.tooManyTags) colors.danger else colors.muted,
                    fontSize = 13.sp,
                )
            }
            state.error?.let { err ->
                Text(
                    text = err.toEditorMessage(),
                    color = colors.danger,
                    fontSize = 13.sp,
                )
            }

            TagSelectionContent(
                state = state,
                canEdit = canEdit,
                onToggleTag = onToggleTag,
                onRemoveNewTag = onRemoveNewTag,
                onRetryRead = onRetryRead,
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TagInputRow(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSelectionContent(
    state: NoteTagEditorState,
    canEdit: Boolean,
    onToggleTag: (String) -> Unit,
    onRemoveNewTag: (String) -> Unit,
    onRetryRead: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val newTags = remember(state.selectedTags) { state.selectedTags.filter { it.id == null } }
    val selectedIds = remember(state.selectedTags) { state.selectedTags.mapNotNull { it.id }.toSet() }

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

@Composable
private fun EditorHeader(
    locked: Boolean,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(onClick = onDismiss, enabled = !locked) {
            Text("取消", color = colors.muted, fontSize = 15.sp)
        }
        Text("编辑标签", color = colors.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        TextButton(onClick = onSave, enabled = canSave) {
            Text(
                text = "保存",
                color = if (canSave || locked) colors.primary else colors.muted,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

private fun TagError.toEditorMessage(): String = when (this) {
    TagError.InvalidName -> "标签不能为空，且不能包含空格、# 或标点符号"
    TagError.NameConflict -> "已存在同名标签，请重新保存"
    TagError.CountChanged -> "标签状态已变化，请重新保存"
    TagError.MissingTag -> "部分标签已不存在，已自动移除"
    TagError.MissingNote -> "该笔记已不存在"
    TagError.WriteFailed -> "保存失败，请重试"
}

@Preview(name = "标签超限 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "标签超限 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "标签编辑面板 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "非法名称 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "保存中 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "加载中 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "读取失败 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "暂无可选标签 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
@Preview(name = "笔记已不存在 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
