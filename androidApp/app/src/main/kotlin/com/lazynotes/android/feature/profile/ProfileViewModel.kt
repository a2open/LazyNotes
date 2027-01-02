package com.lazynotes.android.feature.profile

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lazynotes.android.core.state.AppContainer
import com.lazynotes.android.ui.image.cacheAvatarThumbnail
import com.lazynotes.shared.profile.ProfileState
import com.lazynotes.shared.profile.ProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 个人主页及子页（个人信息、设置、账号与安全）生命周期持有者。
 * 绑定至 [viewModelScope]，在页面退出（[onCleared]）时显式关闭 [store]；
 * 仅主个人主页订阅空间统计，资料更新与退出流程统一回写进程级会话。
 */
class ProfileViewModel(
    private val container: AppContainer,
    observeStats: Boolean = true,
    observeExitDialogs: Boolean = true,
) : ViewModel() {
    private val store: ProfileStore = container.createProfileStore(
        parent = viewModelScope,
        observeStats = observeStats,
        observeExitDialogs = observeExitDialogs,
    )

    /** 供 Compose 按生命周期收集的只读个人主页状态流。 */
    val state: StateFlow<ProfileState> = store.state

    /** 当前构建是否已配置有效的云端认证环境，用于控制登录/注册入口显隐。 */
    val isAuthConfigured: Boolean = container.accountStore?.isConfigured == true

    fun openNicknameEditor() = store.openNicknameEditor()
    fun updateNicknameDraft(text: String) = store.updateNicknameDraft(text)
    fun dismissNicknameEditor() = store.dismissNicknameEditor()
    fun saveNickname() = store.saveNickname()

    /** 请求当前会话立即同步。 */
    fun requestManualSync() = store.requestManualSync()
    fun retryStats() = store.retryStats()
    fun dismissError() = store.dismissError()
    fun requestSignOut() = store.requestSignOut()
    fun dismissSignOutDialog() = store.dismissSignOutDialog()
    fun confirmSignOut() = store.confirmSignOut()
    fun requestDeleteAccount() = store.requestDeleteAccount()
    fun dismissDeleteAccountDialog() = store.dismissDeleteAccountDialog()
    fun sendDeleteCode() = store.sendDeleteCode()
    fun updateDeleteCode(input: String) = store.updateDeleteCode(input)
    fun confirmDeleteAccount() = store.confirmDeleteAccount()

    /** 在后台生成头像缩略图后再交由共享层替换，失败时保留旧头像。 */
    fun replaceAvatarFromUri(uri: Uri) {
        val app = container.application
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { cacheAvatarThumbnail(app, uri) }
            store.replaceAvatar(path.orEmpty())
        }
    }

    override fun onCleared() {
        store.close()
    }
}
