package com.lazynotes.android.core.state

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
import com.lazynotes.shared.account.AccountState
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.account.AuthMode
import com.lazynotes.shared.account.AuthStore
import com.lazynotes.shared.account.ChangePasswordStore
import com.lazynotes.shared.account.createAuthStore as createSharedAuthStore
import com.lazynotes.shared.profile.ProfileStore
import com.lazynotes.shared.profile.createProfileStore as createSharedProfileStore
import com.lazynotes.shared.search.SearchStore
import com.lazynotes.shared.search.createSearchStore as createSharedSearchStore
import com.lazynotes.shared.tags.NoteTagEditorStore
import com.lazynotes.shared.tags.TagManagementStore
import com.lazynotes.shared.tags.createNoteTagEditorStore as createSharedNoteTagEditorStore
import com.lazynotes.shared.tags.createTagManagementStore as createSharedTagManagementStore
import com.lazynotes.shared.timeline.TimelineStore
import com.lazynotes.shared.timeline.createTimelineStore as createSharedTimelineStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 进程级应用依赖容器：封装 `Application` 与私有账号协调器，
 * 仅向业务页面与 ViewModel 暴露只读账号摘要与共享 Store 工厂，隔离根级生命周期和全局弹窗能力。
 */
class AppContainer(
    val application: Application,
    private val accountStore: AccountStore?,
) {
    /** 当前构建是否已配置有效的云端认证环境，用于控制登录/注册入口显隐。 */
    val isAuthConfigured: Boolean get() = accountStore?.isConfigured == true

    /** 当前是否存在可用账号协调器以支持打开改密流程。 */
    val canChangePassword: Boolean get() = accountStore != null

    /** 只读账号会话状态流，供时间线顶栏驱动昵称与头像展示。 */
    val accountState: StateFlow<AccountState?> = accountStore?.state ?: MutableStateFlow(null)

    fun createTimelineStore(
        parent: CoroutineScope,
        replaceDraft: (String) -> Unit,
    ): TimelineStore = createSharedTimelineStore(application, parent, accountStore, replaceDraft)

    fun createProfileStore(
        parent: CoroutineScope,
        observeStats: Boolean = true,
        observeExitDialogs: Boolean = true,
    ): ProfileStore = createSharedProfileStore(
        context = application,
        parent = parent,
        accountStore = accountStore,
        observeStats = observeStats,
        observeExitDialogs = observeExitDialogs,
    )

    fun createAuthStore(
        parent: CoroutineScope,
        initialMode: AuthMode,
    ): AuthStore = createSharedAuthStore(application, parent, accountStore, initialMode)

    fun createSearchStore(
        parent: CoroutineScope,
        initialTagId: String?,
    ): SearchStore = createSharedSearchStore(application, parent, initialTagId, accountStore)

    fun createTagManagementStore(parent: CoroutineScope): TagManagementStore =
        createSharedTagManagementStore(application, parent, accountStore)

    fun createNoteTagEditorStore(
        parent: CoroutineScope,
        noteId: String,
    ): NoteTagEditorStore = createSharedNoteTagEditorStore(application, parent, noteId, accountStore)

    fun createChangePassword(): ChangePasswordStore? = accountStore?.createChangePassword()
}

/** 仅由应用根入口实现的宿主契约：`accountStore` 仅供根 Activity 驱动导航、合并弹窗与前后台同步。 */
internal interface AppContainerOwner {
    val accountStore: AccountStore?
    val appContainer: AppContainer
}

/** 组合树内的进程级应用依赖容器；未显式提供时由 [appViewModel] 回退到游客容器。 */
internal val LocalAppContainer = staticCompositionLocalOf<AppContainer?> { null }

/** 从应用入口获取进程级容器；未实现 [AppContainerOwner] 的宿主回退到纯游客容器。 */
internal fun Application.findAppContainer(): AppContainer =
    (this as? AppContainerOwner)?.appContainer ?: AppContainer(this, accountStore = null)
