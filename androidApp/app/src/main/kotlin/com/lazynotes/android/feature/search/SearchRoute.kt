package com.lazynotes.android.feature.search

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.lazynotes.android.feature.timeline.LocateNoteResult
import com.lazynotes.android.ui.effect.SystemBroadcastEffect

/**
 * 组合检索路由容器：由当前导航条目作用域提供 [SearchViewModel]，
 * 负责响应前台/时区刷新，以及将选中的笔记 ID 通过 [LocalResultEventBus] 回传给首页。
 */
@Composable
internal fun SearchRoute(
    initialTagId: String?,
    onBack: () -> Unit,
    onFinishToTimeline: () -> Unit,
    viewModel: SearchViewModel = viewModel(factory = remember(initialTagId) { SearchViewModel.factory(initialTagId) }),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resultEventBus = LocalResultEventBus.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshTime()
    }

    SystemBroadcastEffect(Intent.ACTION_TIMEZONE_CHANGED) {
        viewModel.refreshTime()
    }

    val actions = remember(viewModel, onBack, onFinishToTimeline, resultEventBus) {
        SearchActions(
            onBack = onBack,
            onUpdateKeyword = viewModel::updateKeyword,
            onSetDates = viewModel::setDates,
            onToggleTag = viewModel::toggleTag,
            onToggleUntagged = viewModel::toggleUntagged,
            onReset = viewModel::reset,
            onRetryRead = viewModel::retryRead,
            onSelectNote = { noteId ->
                // 业务页面自己投递回传结果，导航器仅负责通用退回根页动作。
                resultEventBus.sendResult(LocateNoteResult(noteId))
                onFinishToTimeline()
            },
        )
    }

    SearchScreen(state = state, actions = actions)
}
