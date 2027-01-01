package com.lazynotes.shared.account

import com.lazynotes.shared.sync.GuestMergeCoordinator
import com.lazynotes.shared.sync.GuestMergePreview
import com.lazynotes.shared.sync.GuestMergeResult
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
import org.cpf.kotlin.akinterop.annotation.KNExportClass

/**
 * 登录后检测到本机游客笔记时展示的合并确认弹窗状态。
 * @property email 即将迁入的目标账号邮箱。
 * @property noteCount 打开弹窗时的游客笔记数，实际迁入范围以确认事务读取的全部游客笔记为准。
 * @property merging 是否正在写入目标空间并登记同步队列。
 * @property failed 本次合并失败，游客记录仍保留。
 * @property needsCorrection 游客正文或标签不合规，需要回到游客空间修正。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class GuestMergeDialogState internal constructor(
    val email: String,
    val noteCount: Int,
    val merging: Boolean = false,
    val failed: Boolean = false,
    val needsCorrection: Boolean = false,
) {
    /** 未改动的非法内容不能通过反复确认恢复。 */
    val canConfirm: Boolean get() = !merging && !needsCorrection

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
                _dialog.value =
                    GuestMergeDialogState(email = preview.email, noteCount = preview.count)
            }
        }
    }

    /** 用户选择暂不合并：丢弃预览且不写入任何记录，游客笔记保留在本机游客空间。 */
    fun dismiss() {
        if (_dialog.value?.merging == true) return
        clear()
    }

    /** 用户确认合并：在单事务内迁入账号空间并清空游客源，完成后唤醒同步上传。 */
    fun confirm() {
        val opener = openMerge ?: return
        val preview = activePreview ?: return
        val current = _dialog.value ?: return
        if (!current.canConfirm) return
        val accountNow = session.state.value
        if (accountNow?.scope === preview.scope && accountNow.access == AccountAccess.Pending) {
            _dialog.value = current.copy(merging = false, failed = true)
            return
        }
        _dialog.value = current.copy(merging = true, failed = false)
        confirmJob = scope.launch {
            val outcome = trySuspend {
                withContext(ioDispatcher) { opener(session).confirm(preview) }
            }
            // 若等待期间会话已切换或用户关闭了旧弹窗，丢弃迟到结果。
            if (activePreview !== preview) return@launch
            outcome.fold(
                onSuccess = { result ->
                    when (result) {
                        GuestMergeResult.Accepted -> {
                            clear()
                            onMerged()
                        }

                        GuestMergeResult.InvalidInput -> {
                            _dialog.value =
                                current.copy(merging = false, failed = true, needsCorrection = true)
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
