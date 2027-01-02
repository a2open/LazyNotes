package com.lazynotes.android.core.state

import android.app.Application
import androidx.compose.runtime.staticCompositionLocalOf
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

/**
 * 进程级应用依赖容器：集中持有 `Application` 与 [accountStore]，
 * 并为各业务 ViewModel 提供统一的共享 Store 工厂入口。
 */
class AppContainer(
    val application: Application,
    /** 进程级账号会话协调器；未启用账号功能或测试环境下为空（按游客模式运行）。 */
    val accountStore: AccountStore?,
) {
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

    /** 释放进程级依赖资源。 */
    fun close() {
        accountStore?.close()
    }
}

/** 由应用入口持有唯一进程级容器，页面只借用实例，不负责关闭。 */
internal interface AppContainerOwner {
    val appContainer: AppContainer
}

/** 组合树内的进程级应用依赖容器；未显式提供时由 [appViewModel] 回退到游客容器。 */
internal val LocalAppContainer = staticCompositionLocalOf<AppContainer?> { null }

/** 从应用入口获取进程级容器；未实现 [AppContainerOwner] 的宿主回退到纯游客容器。 */
internal fun Application.findAppContainer(): AppContainer =
    (this as? AppContainerOwner)?.appContainer ?: AppContainer(this, accountStore = null)
