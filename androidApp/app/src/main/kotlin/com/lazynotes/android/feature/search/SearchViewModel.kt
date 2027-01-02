package com.lazynotes.android.feature.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lazynotes.android.core.state.findAccountStore
import com.lazynotes.shared.search.SearchDay
import com.lazynotes.shared.search.SearchPeriod
import com.lazynotes.shared.search.SearchState
import com.lazynotes.shared.search.SearchStore
import com.lazynotes.shared.search.createSearchStore
import kotlinx.coroutines.flow.StateFlow

/**
 * 组合检索页生命周期持有者，绑定到当前导航条目的 [viewModelScope]，出栈清理时关闭 [store]。
 */
class SearchViewModel(
    application: Application,
    initialTagId: String?,
) : AndroidViewModel(application) {
    private val store: SearchStore = createSearchStore(
        context = application,
        account = application.findAccountStore()?.state?.value,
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

    companion object {
        /** 按导航参数创建带预选标签的 [SearchViewModel]。 */
        fun factory(initialTagId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = requireNotNull(this[APPLICATION_KEY])
                SearchViewModel(application = app, initialTagId = initialTagId)
            }
        }
    }
}
