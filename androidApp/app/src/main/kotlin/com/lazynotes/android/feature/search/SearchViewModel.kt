package com.lazynotes.android.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.android.core.state.AppContainer
import com.lazynotes.shared.search.SearchDay
import com.lazynotes.shared.search.SearchPeriod
import com.lazynotes.shared.search.SearchState
import com.lazynotes.shared.search.SearchStore
import kotlinx.coroutines.flow.StateFlow

/**
 * 组合检索页生命周期持有者，绑定到当前导航条目的 [viewModelScope]，出栈清理时关闭 [store]。
 */
class SearchViewModel(
    container: AppContainer,
    initialTagId: String?,
) : ViewModel() {
    private val store: SearchStore = container.createSearchStore(
        parent = viewModelScope,
        initialTagId = initialTagId,
    )

    val state: StateFlow<SearchState> = store.state

    fun updateKeyword(keyword: String) = store.updateKeyword(keyword)
    fun toggleTag(id: String) = store.toggleTag(id)
    fun toggleUntagged() = store.toggleUntagged()
    fun updateDateFilter(period: SearchPeriod, start: SearchDay?, end: SearchDay?) =
        store.setDates(period, start, end)

    fun resetFilters() = store.reset()
    fun retryRead() = store.retryRead()
    fun refreshTime() = store.refreshTime()

    override fun onCleared() {
        store.close()
    }
}
