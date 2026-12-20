package com.lazynotes.android.feature.timeline

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lazynotes.android.ui.SystemBroadcastEffect
import com.lazynotes.shared.timeline.TimelineError

/**
 * 首页路由容器：按生命周期收集 [TimelineViewModel.state]，处理前台/时区刷新、剪贴板与一次性 Toast 提示。
 */
@Composable
fun TimelineRoute(viewModel: TimelineViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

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
            TimelineError.ReadFailed -> "加载失败，点击重试"
            TimelineError.WriteFailed -> "保存失败，请重试"
            TimelineError.MissingNote -> "笔记已不存在"
            null -> return@LaunchedEffect
        }
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    val actions = remember(viewModel, context) {
        TimelineActions(
            onRetrySave = viewModel::retrySave,
            onSubmit = viewModel::submit,
            onRequestEdit = viewModel::requestEdit,
            onCancelEdit = viewModel::cancelEdit,
            onRequestDelete = viewModel::requestDelete,
            onConfirm = viewModel::confirm,
            onDismiss = viewModel::dismiss,
            onRetryRead = viewModel::retryRead,
            onAcknowledgeScroll = viewModel::acknowledgeScroll,
            onCopyFullText = { body ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("note", body))
                // Android 13 起系统会显示剪贴板预览，避免重复提示。
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    Toast.makeText(context, "已复制", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }
    TimelineScreen(state = state, input = viewModel.input, actions = actions)
}
