package com.lazynotes.android.feature.auth

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.lazynotes.android.core.state.findAccountStore
import com.lazynotes.android.ui.image.cacheAvatarThumbnail
import com.lazynotes.shared.account.AuthMode
import com.lazynotes.shared.account.AuthState
import com.lazynotes.shared.account.AuthStore
import com.lazynotes.shared.account.createAuthStore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 登录与注册页面生命周期持有者。
 * 绑定至 [viewModelScope]，在页面销毁（[onCleared]）时关闭 [store] 并回收未提交的头像缓存。
 */
class AuthViewModel(
    application: Application,
    initialMode: AuthMode,
) : AndroidViewModel(application) {
    private val store: AuthStore = createAuthStore(
        context = application,
        parent = viewModelScope,
        accountStore = application.findAccountStore(),
        initialMode = initialMode,
    )

    /** 供 Compose 按生命周期收集的只读认证表单状态流。 */
    val state: StateFlow<AuthState> = store.state

    fun switchMode() = store.switchMode()
    fun updateEmail(input: String) = store.updateEmail(input)
    fun updatePassword(input: String) = store.updatePassword(input)
    fun updateVerificationCode(input: String) = store.updateVerificationCode(input)
    fun sendVerificationCode() = store.sendVerificationCode()
    fun updateNickname(input: String) = store.updateNickname(input)
    fun clearAvatar() = store.clearAvatar()
    fun submit() = store.submit()

    /** 在 IO 线程生成头像缩略图后交给共享层暂存，供注册成功后异步上传。 */
    fun replaceAvatarFromUri(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) {
                val created = cacheAvatarThumbnail(app, uri)
                // 解码期间若页面已关闭，立即回收刚写入缓存的临时文件避免残留。
                if (created != null && !currentCoroutineContext().isActive) {
                    File(created).delete()
                    return@withContext null
                }
                created
            }
            if (path != null) store.replaceAvatar(path)
        }
    }

    override fun onCleared() {
        store.close()
    }

    companion object {
        /** 按初始认证模式创建 [AuthViewModel]。 */
        fun factory(register: Boolean): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = requireNotNull(this[APPLICATION_KEY])
                AuthViewModel(
                    application = app,
                    initialMode = if (register) AuthMode.Register else AuthMode.Login,
                )
            }
        }
    }
}
