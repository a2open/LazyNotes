package com.lazynotes.android.feature.search

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.lazynotes.android.core.state.appViewModel

/**
 * 组合检索路由容器：由当前导航条目作用域提供 [SearchViewModel]，
 * 恢复前台时校准日期筛选，选中笔记后通过 [LocalResultEventBus] 将 ID 回传给首页。
 *
 * @param initialTagId 进入页面时预选的标签 ID，为空时默认不筛选标签。
 * @param onFinishToTimeline 选中某条笔记并投递结果后退回首页时间线的回调。
 */
@Composable
internal fun SearchRoute(
    initialTagId: String?,
    onBack: () -> Unit,
    onFinishToTimeline: () -> Unit,
    viewModel: SearchViewModel = appViewModel { container ->
        SearchViewModel(
            container = container,
            initialTagId = initialTagId,
        )
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resultEventBus = LocalResultEventBus.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshTime() }

    val actions = remember(viewModel, onBack, resultEventBus, onFinishToTimeline) {
        SearchActions(
            onBack = onBack,
            onUpdateKeyword = viewModel::updateKeyword,
            onUpdateDateFilter = viewModel::updateDateFilter,
            onToggleTag = viewModel::toggleTag,
            onToggleUntagged = viewModel::toggleUntagged,
            onResetFilters = viewModel::resetFilters,
            onRetryRead = viewModel::retryRead,
            onSelectNote = { noteId ->
                // 业务页面自己投递回传结果，导航器仅负责通用退回根页动作。
                resultEventBus.sendResult(SelectedNoteResult(noteId))
                onFinishToTimeline()
            },
        )
    }

    SearchScreen(state = state, actions = actions)
}
