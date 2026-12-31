package com.lazynotes.android.feature.search

import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.lazynotes.android.ui.effect.SystemBroadcastEffect
import com.lazynotes.android.ui.format.NoteTimeFormatter

/**
 * 组合检索路由容器：由当前导航条目作用域提供 [SearchViewModel]，
 * 负责响应前台/时区刷新，以及将选中的笔记 ID 通过 [LocalResultEventBus] 回传给首页。
 *
 * @param initialTagId 进入页面时预选的标签 ID，为空时默认不筛选标签。
 * @param onFinishToTimeline 选中某条笔记并投递结果后退回首页时间线的回调。
 */
@Composable
internal fun SearchRoute(
    initialTagId: String?,
    onBack: () -> Unit,
    onFinishToTimeline: () -> Unit,
    viewModel: SearchViewModel = viewModel(
        factory = remember(initialTagId) {
            SearchViewModel.factory(initialTagId)
        }
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val resultEventBus = LocalResultEventBus.current

    val locale = LocalConfiguration.current.locales[0]
    var timeFormatter by remember(locale) { mutableStateOf(NoteTimeFormatter(locale = locale)) }

    // 即使检索结果未变，跨日或切换时区后也要刷新已显示的相对日期。
    fun refreshTime() {
        timeFormatter = NoteTimeFormatter(locale = locale)
        viewModel.refreshTime()
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshTime() }
    SystemBroadcastEffect(
        Intent.ACTION_TIMEZONE_CHANGED,
        Intent.ACTION_DATE_CHANGED,
        Intent.ACTION_TIME_CHANGED,
    ) { refreshTime() }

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

    SearchScreen(
        timeFormatter = timeFormatter,
        state = state,
        actions = actions,
    )
}
