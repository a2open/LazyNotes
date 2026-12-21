package com.lazynotes.android.feature.tags

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lazynotes.shared.tags.TagError

/** 标签管理路由容器：由当前导航条目作用域提供 [TagManagementViewModel]，按生命周期收集状态。 */
@Composable
internal fun TagManagementRoute(
    onBack: () -> Unit,
    onOpenTagSearch: (String) -> Unit,
    viewModel: TagManagementViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.error) {
        if (state.error == TagError.MissingTag) {
            Toast.makeText(context, "标签已不存在", Toast.LENGTH_SHORT).show()
        }
    }

    val actions = remember(viewModel, onBack, onOpenTagSearch) {
        TagManagementActions(
            onBack = onBack,
            onSelectTag = onOpenTagSearch,
            onRequestRename = viewModel::requestRename,
            onUpdateName = viewModel::updateName,
            onRequestDelete = viewModel::requestDelete,
            onDismissDialog = viewModel::dismiss,
            onConfirmRename = viewModel::confirmRename,
            onConfirmDelete = viewModel::confirmDelete,
            onRetryRead = viewModel::retryRead,
        )
    }

    TagManagementScreen(state = state, actions = actions)
}
