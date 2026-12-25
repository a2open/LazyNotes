package com.lazynotes.android.feature.timeline

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.result.ResultEffect
import com.lazynotes.android.feature.search.SelectedNoteResult
import com.lazynotes.android.feature.timeline.components.NoteTagEditorSheet
import com.lazynotes.android.ui.effect.CollectEventEffect
import com.lazynotes.android.ui.effect.SystemBroadcastEffect
import com.lazynotes.shared.timeline.TimelineError
import kotlinx.coroutines.android.awaitFrame

/**
 * 首页路由容器：由当前导航条目作用域提供 [TimelineViewModel]，
 * 负责前台/时区刷新、消费检索定位结果、剪贴板、标签编辑面板与导航回调。
 */
@Composable
internal fun TimelineRoute(
    onOpenProfile: () -> Unit,
    onOpenSearch: (String?) -> Unit,
    onOpenChatInfo: () -> Unit,
    viewModel: TimelineViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accountState by viewModel.accountState.collectAsStateWithLifecycle()
    val editingTagNoteId by viewModel.editingTagNoteId.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val inputFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    CollectEventEffect(viewModel.uiEvents) { event ->
        when (event) {
            TimelineUiEvent.RequestInputFocus -> {
                // 回填事件早于编辑状态发布，下一帧再聚焦，让确认框先退出。
                awaitFrame()
                inputFocus.requestFocus()
                keyboard?.show()
            }
        }
    }

    // 接收检索页退回首页时投递的一次性定位目标。
    ResultEffect<SelectedNoteResult> { result ->
        viewModel.locateNote(result.noteId)
    }

    // 恢复前台时刷新时间标签，确保后台跨午夜或修改系统时间后能立即更新。
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshTime()
    }

    // 监听系统时区变更广播，即时重算时间头。
    SystemBroadcastEffect(Intent.ACTION_TIMEZONE_CHANGED) {
        viewModel.refreshTime()
    }

    // 错误状态变化且非空时弹一次提示；ReadFailed 与空态或顶部横幅同时展示。
    LaunchedEffect(state.error) {
        val message = when (state.error) {
            TimelineError.WriteFailed -> "保存失败，请重试"
            TimelineError.MissingNote -> "笔记已不存在"
            // 读取失败时，横幅或失败页已提供重试入口。
            TimelineError.ReadFailed, null -> return@LaunchedEffect
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val actions = remember(viewModel, context, onOpenProfile, onOpenSearch, onOpenChatInfo) {
        TimelineActions(
            onRetrySave = viewModel::retrySave,
            onRetrySync = viewModel::retrySync,
            onSubmitNote = viewModel::submitNote,
            onRequestEdit = viewModel::requestEdit,
            onCancelEdit = viewModel::cancelEdit,
            onDeleteNote = viewModel::deleteNote,
            onConfirmDiscardDraft = viewModel::confirmDiscardDraft,
            onDismissDiscardConfirmation = viewModel::dismissDiscardConfirmation,
            onRetryRead = viewModel::retryRead,
            onAcknowledgeScroll = viewModel::acknowledgeScroll,
            onCopyFullText = { body ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("note", body))
                Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
            },
            onOpenProfile = onOpenProfile,
            onOpenSearch = { onOpenSearch(null) },
            onOpenChatInfo = onOpenChatInfo,
            onOpenTagSearch = { tagId -> onOpenSearch(tagId) },
            onOpenTagEditor = viewModel::openTagEditor,
        )
    }

    TimelineScreen(
        state = state,
        input = viewModel.input,
        actions = actions,
        inputFocus = inputFocus,
        title = accountState?.timelineTitle,
        avatarPath = accountState?.avatarUrl,
    )

    editingTagNoteId?.let { noteId ->
        NoteTagEditorSheet(
            noteId = noteId,
            onDismiss = viewModel::dismissTagEditor,
        )
    }
}
