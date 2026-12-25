package com.lazynotes.shared.account

import com.lazynotes.shared.notes.GuestMergeCoordinator
import com.lazynotes.shared.notes.GuestMergePreview
import com.lazynotes.shared.notes.GuestMergeResult
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 登录后检测到本机游客笔记时展示的合并确认弹窗状态。
 * @property email 即将迁入的目标账号邮箱。
 * @property noteCount 本次待确认合并的游客笔记数量。
 * @property merging 是否正在写入目标空间并登记同步队列。
 * @property reviewRequired 预览后游客笔记发生变动，需按最新数量重新确认。
 * @property failed 本次合并写入失败，可重试或暂不合并。
 */
@ConsistentCopyVisibility
data class GuestMergeDialogState internal constructor(
    val email: String,
    val noteCount: Int,
    val merging: Boolean = false,
    val reviewRequired: Boolean = false,
    val failed: Boolean = false,
) {
    /** 正在提交事务期间禁止关闭，避免用户误以为操作已取消。 */
    val canDismiss: Boolean get() = !merging
}

/**
 * 组合在 [AccountStore] 内的游客笔记合并弹窗控制器。
 * 保证预览检查与确认事务都在应用级作用域中执行，不受 `sessionKey` 切换销毁登录页的影响。
 */
internal class GuestMergeController(
    private val scope: CoroutineScope,
    private val session: AccountSession,
    private val openMerge: (suspend (AccountSession) -> GuestMergeCoordinator)?,
    private val ioDispatcher: CoroutineDispatcher,
    private val onMerged: () -> Unit,
) {
    private val _dialog = MutableStateFlow<GuestMergeDialogState?>(null)
    val dialog: StateFlow<GuestMergeDialogState?> = _dialog.asStateFlow()

    private var activePreview: GuestMergePreview? = null
    private var checkingScope: SessionScope? = null
    private var checkJob: Job? = null
    private var confirmJob: Job? = null

    init {
        session.state.onEach { account ->
            val owner = activePreview?.scope ?: checkingScope
            // 仅退出、会话明确失效或切到其他代次时彻底清理；同代次短暂 Pending（如续期遇断网）保留弹窗待恢复。
            if (account == null || account.access == AccountAccess.ReauthenticationRequired) {
                clear()
            } else if (owner != null && account.scope !== owner) {
                clear()
            }
        }.launchIn(scope)
    }

    /** 在交互式登录或注册激活新会话后检查是否存在可迁入的游客笔记。 */
    fun checkAfterLogin(targetScope: SessionScope) {
        val opener = openMerge ?: return
        clear()
        checkingScope = targetScope
        checkJob = scope.launch {
            val preview = trySuspend {
                withContext(ioDispatcher) { opener(session).preview() }
            }.getOrNull()
            if (checkingScope !== targetScope) return@launch
            checkingScope = null
            val current = session.state.value
            if (preview != null && preview.scope === targetScope &&
                current?.scope === targetScope && current.access == AccountAccess.Active
            ) {
                activePreview = preview
                _dialog.value = GuestMergeDialogState(email = preview.email, noteCount = preview.count)
            }
        }
    }

    /** 用户选择暂不合并：丢弃预览且不写入任何记录，游客笔记保留在本机游客空间。 */
    fun dismiss() {
        if (_dialog.value?.merging == true) return
        clear()
    }

    /** 用户确认合并：校验快照一致性并写入账号空间，完成后唤醒同步上传。 */
    fun confirm() {
        val opener = openMerge ?: return
        val preview = activePreview ?: return
        val current = _dialog.value ?: return
        if (current.merging) return
        val accountNow = session.state.value
        if (accountNow?.scope === preview.scope && accountNow.access == AccountAccess.Pending) {
            _dialog.value = current.copy(merging = false, failed = true)
            return
        }
        _dialog.value = current.copy(merging = true, failed = false)
        confirmJob = scope.launch {
            val outcome = trySuspend {
                withContext(ioDispatcher) {
                    val coordinator = opener(session)
                    val result = coordinator.confirm(preview)
                    val refreshed = if (result == GuestMergeResult.ReviewRequired) coordinator.preview() else null
                    result to refreshed
                }
            }
            // 若等待期间会话已切换或用户关闭了旧弹窗，丢弃迟到结果。
            if (activePreview !== preview) return@launch
            outcome.fold(
                onSuccess = { (result, refreshed) ->
                    when (result) {
                        GuestMergeResult.Accepted -> {
                            clear()
                            onMerged()
                        }
                        GuestMergeResult.ReviewRequired -> {
                            val account = session.state.value
                            if (refreshed != null && refreshed.scope === preview.scope &&
                                account?.scope === preview.scope && account.access == AccountAccess.Active
                            ) {
                                activePreview = refreshed
                                _dialog.value = GuestMergeDialogState(
                                    email = refreshed.email,
                                    noteCount = refreshed.count,
                                    reviewRequired = true,
                                )
                            } else if (account?.scope === preview.scope && account.access == AccountAccess.Pending) {
                                _dialog.value = current.copy(merging = false, failed = true)
                            } else {
                                clear()
                            }
                        }
                        GuestMergeResult.SessionChanged -> {
                            val account = session.state.value
                            if (account?.scope === preview.scope && account.access == AccountAccess.Pending) {
                                _dialog.value = current.copy(merging = false, failed = true)
                            } else {
                                clear()
                            }
                        }
                    }
                },
                onFailure = {
                    _dialog.value = current.copy(merging = false, failed = true)
                },
            )
        }
    }

    private fun clear() {
        checkJob?.cancel()
        confirmJob?.cancel()
        checkingScope = null
        activePreview = null
        _dialog.value = null
    }
}
