package com.lazynotes.android.feature.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lazynotes.android.feature.tags.components.TagInputRow
import com.lazynotes.android.feature.tags.components.TagSelectionContent
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.tags.NoteTagEditorState
import com.lazynotes.shared.tags.TagError
import kotlinx.coroutines.launch

/**
 * 单条笔记标签编辑宿主：只需传入 [noteId]，通过 [NoteTagEditorViewModel] 跨配置变更保留会话，
 * 关闭时释放底层 Store，不影响首页草稿。
 *
 * @param onDismiss 面板退场并释放会话后的关闭回调。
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

/**
 * 单条笔记标签编辑纯 UI 面板：支持勾选已有标签、新建标签、移除未保存标签与失败重试。
 *
 * @param onToggleTag 切换已有标签选中态的回调，参数为标签 ID。
 * @param onAddNewTag 提交待新建标签名回调，返回 true 表示校验通过并已加入待新建列表（用于清空输入框）。
 * @param onRemoveNewTag 移除待新建标签的回调，参数为待新建标签名称。
 * @param locked 是否锁定全部编辑与取消交互（写入中、已保存或正在收起），默认取写入或已保存态。
 */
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
    val canEdit =
        !state.loading && !state.readFailed && !locked && state.error != TagError.MissingNote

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
    TagError.InvalidName -> "标签不能为空，也不能含空白、不可见字符或「#，。！？、,!?」"
    TagError.NameConflict -> "已存在同名标签，请重新保存"
    TagError.CountChanged -> "标签状态已变化，请重新保存"
    TagError.MissingTag -> "部分标签已不存在，已自动移除"
    TagError.MissingNote -> "该笔记已不存在"
    TagError.WriteFailed -> "保存失败，请重试"
}
