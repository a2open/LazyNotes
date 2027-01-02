package com.lazynotes.android.feature.tags

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lazynotes.android.core.state.appViewModel
import com.lazynotes.shared.tags.TagError

/**
 * 标签管理路由容器：由当前导航条目作用域提供 [TagManagementViewModel]，按生命周期收集状态。
 *
 * @param onOpenTagSearch 点击某标签行进入组合检索页的回调，参数为选中标签 ID。
 */
@Composable
internal fun TagManagementRoute(
    onBack: () -> Unit,
    onOpenTagSearch: (String) -> Unit,
    viewModel: TagManagementViewModel = appViewModel { TagManagementViewModel(it) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.error) {
        if (state.error == TagError.MissingTag) {
            Toast.makeText(context, "标签已不存在", Toast.LENGTH_SHORT).show()
        }
    }

    TagManagementScreen(
        state = state,
        onBack = onBack,
        onSelectTag = onOpenTagSearch,
        onRequestRename = viewModel::requestRename,
        onUpdateRenameInput = viewModel::updateRenameInput,
        onRequestDelete = viewModel::requestDelete,
        onDismissDialog = viewModel::dismissDialog,
        onConfirmRename = viewModel::confirmRename,
        onConfirmDelete = viewModel::confirmDelete,
        onRetryRead = viewModel::retryRead,
    )
}
