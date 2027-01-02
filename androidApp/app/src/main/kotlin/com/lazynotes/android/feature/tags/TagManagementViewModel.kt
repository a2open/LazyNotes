package com.lazynotes.android.feature.tags

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.android.core.state.findAccountStore
import com.lazynotes.shared.tags.TagManagementState
import com.lazynotes.shared.tags.TagManagementStore
import com.lazynotes.shared.tags.createTagManagementStore
import kotlinx.coroutines.flow.StateFlow

/**
 * 标签管理页生命周期持有者，绑定到当前导航条目的 [viewModelScope]，出栈清理时关闭 [store]。
 */
class TagManagementViewModel(application: Application) : AndroidViewModel(application) {
    private val store: TagManagementStore = createTagManagementStore(
        application,
        viewModelScope,
        application.findAccountStore()?.state?.value
    )

    val state: StateFlow<TagManagementState> = store.state

    fun requestRename(id: String) = store.requestRename(id)
    fun updateRenameInput(name: String) = store.updateName(name)
    fun requestDelete(id: String) = store.requestDelete(id)
    fun dismissDialog() = store.dismiss()
    fun confirmRename() = store.confirmRename()
    fun confirmDelete() = store.confirmDelete()
    fun retryRead() = store.retryRead()

    override fun onCleared() {
        store.close()
    }
}
