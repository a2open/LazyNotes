package com.lazynotes.shared.tags

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.notes.TagRepository
import com.lazynotes.shared.notes.TagResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 标签管理弹窗类型；使用枚举确保 Kotlin 与 SKIE 均可进行穷尽分支检查。 */
@KNExportClass(exportAll = true)
enum class TagDialogKind { Rename, Delete }

/**
 * 标签管理页互斥弹窗快照。
 * [TagDialogKind.Rename] 使用 [renameInput] 保存输入草稿；
 * [TagDialogKind.Delete] 使用 [tag] 固定确认时的受影响笔记数，避免列表刷新静默替换。
 */
@KNExportClass(exportAll = true)
class TagManagementDialog internal constructor(
    /** 弹窗类型。 */
    val kind: TagDialogKind,
    /** 目标标签快照。 */
    val tag: TagItem,
    /** 重命名弹窗的输入草稿；删除弹窗下为空字符串。 */
    val renameInput: String = "",
)

/**
 * 标签管理页的不可变快照。
 * 主列表区展示优先使用 [viewState] 与 [showReadErrorBanner]。
 */
@KNExportClass
@ConsistentCopyVisibility
data class TagManagementState internal constructor(
    /** 当前仍在使用的全库标签及关联笔记数。 */
    @KNExportField
    val tags: List<TagItem> = emptyList(),
    /** 首次加载或手动重试读取中。 */
    @KNExportField
    val loading: Boolean = true,
    /** 标签列表订阅失败；恢复读取期间保留已有 [tags] 和已打开的 [dialog]。 */
    @KNExportField
    val readFailed: Boolean = false,
    /** 当前打开的重命名或删除确认弹窗，为空表示无弹窗。 */
    @KNExportField
    val dialog: TagManagementDialog? = null,
    /** 正在提交改名或删除事务；为 true 时禁止再次确认。 */
    @KNExportField
    val writing: Boolean = false,
    /** 最近一次改名或删除操作失败原因；与 [readFailed] 相互独立。 */
    @KNExportField
    val error: TagError? = null,
) {
    /** 弹窗显示期间读失败时保留输入，恢复读取后才允许确认。 */
    @KNExportField
    val canConfirm: Boolean get() = !loading && !readFailed && !writing && dialog != null

    /** 仅在加载完成且读取成功时，空列表才视为真正的空态。 */
    val isEmpty: Boolean get() = tags.isEmpty() && !loading && !readFailed

    /** 标签管理列表展示状态：已有标签时，重试中或读取异常仍保留当前列表。 */
    @KNExportField
    val viewState: ViewState
        get() = when {
            loading && tags.isEmpty() -> ViewState.Loading
            readFailed && tags.isEmpty() -> ViewState.Failure
            isEmpty -> ViewState.Empty
            else -> ViewState.Success
        }

    /** 已有旧标签但读取异常时，在列表上方展示重试横幅。 */
    @KNExportField
    val showReadErrorBanner: Boolean get() = readFailed && tags.isNotEmpty()

    /** 列表未变时复用已转换的数组，避免弹窗输入和读取重试重复传输标签。 */
    @KNExportFunction
    fun sharesTagsWith(previous: TagManagementState): Boolean = tags === previous.tags
}

/** 标签管理页在主线程创建并调用，退出时关闭。 */
@KNExportClass
class TagManagementStore internal constructor(
    parent: CoroutineScope,
    private val repository: suspend () -> TagRepository,
) {
    private val session = TagSession(parent, repository)
    private val mutable = MutableStateFlow(TagManagementState())

    /** 鸿蒙的页面订阅与标签会话共用生命周期。 */
    internal val scope get() = session.scope

    /** 页面只读状态，原生收集任务由页面取消。 */
    val state = mutable.asStateFlow()

    /** 当前最新不可变快照。 */
    @KNExportField
    val snapshot: TagManagementState get() = mutable.value
    private val current get() = mutable.value
    private val editable get() = session.scope.isActive && !current.writing

    init {
        observe()
    }

    private fun observe() = session.observe { tags ->
        mutable.value =
            current.copy(tags = tags ?: current.tags, loading = false, readFailed = tags == null)
    }

    /** 读取失败后保留输入并重新订阅。 */
    @KNExportFunction
    fun retryRead() {
        if (!session.scope.isActive || !current.readFailed || current.loading) return
        mutable.value = current.copy(loading = true)
        observe()
    }

    /** 以当前名称开始编辑。 */
    @KNExportFunction
    fun requestRename(id: String) {
        if (!editable) return
        val tag = current.tags.find { it.id == id } ?: return
        mutable.value = current.copy(
            dialog = TagManagementDialog(TagDialogKind.Rename, tag, tag.name),
            error = null,
        )
    }

    /** 保留未提交文本，冲突后可继续修改。 */
    @KNExportFunction
    fun updateName(name: String) {
        val dialog = current.dialog ?: return
        if (editable && dialog.kind == TagDialogKind.Rename) {
            mutable.value = current.copy(
                dialog = TagManagementDialog(TagDialogKind.Rename, dialog.tag, name),
                error = null,
            )
        }
    }

    /** 记录本次确认的影响数量。 */
    @KNExportFunction
    fun requestDelete(id: String) {
        if (!editable) return
        val tag = current.tags.find { it.id == id } ?: return
        mutable.value = current.copy(
            dialog = TagManagementDialog(TagDialogKind.Delete, tag),
            error = null,
        )
    }

    /** 取消当前操作，不提交。 */
    @KNExportFunction
    fun dismiss() {
        if (editable) mutable.value = current.copy(dialog = null, error = null)
    }

    /** 提交重命名；名称非法时就地提示 [TagError.InvalidName]。 */
    @KNExportFunction
    fun confirmRename() {
        val old = current
        if (!session.scope.isActive || !old.canConfirm) return
        val dialog = old.dialog?.takeIf { it.kind == TagDialogKind.Rename } ?: return
        if (tagNameError(dialog.renameInput) != null) {
            mutable.value = old.copy(error = TagError.InvalidName)
            return
        }
        runDialogWrite(
            old,
            operation = { repository().renameTag(dialog.tag.id, dialog.renameInput.trimTagName()) }
        )
    }

    /** 提交删除；关联数量变化时保留弹窗并更新最新数量供再次确认。 */
    @KNExportFunction
    fun confirmDelete() {
        val old = current
        if (!session.scope.isActive || !old.canConfirm) return
        val dialog = old.dialog?.takeIf { it.kind == TagDialogKind.Delete } ?: return
        runDialogWrite(
            old,
            operation = {
                repository().deleteTag(
                    dialog.tag.id,
                    dialog.tag.count
                )
            }
        ) { next, result ->
            if (result is TagResult.CountChanged) {
                next.copy(
                    dialog = TagManagementDialog(
                        TagDialogKind.Delete,
                        dialog.tag.copy(count = result.count)
                    )
                )
            } else {
                next
            }
        }
    }

    private fun runDialogWrite(
        old: TagManagementState,
        operation: suspend () -> TagResult,
        onResult: (TagManagementState, TagResult?) -> TagManagementState = { next, _ -> next },
    ) {
        mutable.value = old.copy(writing = true, error = null)
        session.write(operation) { result ->
            val next = current.copy(writing = false, error = result.error())
            mutable.value = when (result) {
                TagResult.Saved, TagResult.MissingTag -> next.copy(dialog = null)
                else -> onResult(next, result)
            }
        }
    }

    /** 终止订阅和写入。 */
    @KNExportFunction
    fun close() = session.close()
}
