package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.TagRepository
import com.lazynotes.shared.notes.TagResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive

/** 删除确认使用用户实际看到的数量，列表刷新不能偷偷替换确认内容。 */
@ConsistentCopyVisibility
data class TagManagementState internal constructor(
    val tags: List<TagItem> = emptyList(),
    val loading: Boolean = true,
    val readFailed: Boolean = false,
    val renamingId: String? = null,
    val name: String = "",
    val deleting: TagItem? = null,
    val writing: Boolean = false,
    val error: TagError? = null,
)

/** 标签管理页在主线程创建并调用，退出时关闭。 */
class TagManagementStore internal constructor(
    parent: CoroutineScope,
    private val repository: suspend () -> TagRepository,
) {
    private val session = TagSession(parent, repository)
    private val mutable = MutableStateFlow(TagManagementState())
    /** 页面只读状态，原生收集任务由页面取消。 */
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private val editable get() = session.scope.isActive && !current.writing

    init { observe() }

    private fun observe() = session.observe { tags ->
        mutable.value = current.copy(tags = tags ?: current.tags, loading = false, readFailed = tags == null)
    }

    /** 读取失败后保留输入并重新订阅。 */
    fun retryRead() {
        if (!session.scope.isActive || !current.readFailed || current.loading) return
        mutable.value = current.copy(loading = true)
        observe()
    }

    /** 以当前名称开始编辑。 */
    fun requestRename(id: String) {
        if (!editable) return
        val tag = current.tags.find { it.id == id } ?: return
        mutable.value = current.copy(renamingId = id, name = tag.name, deleting = null, error = null)
    }

    /** 保留未提交文本，冲突后可继续修改。 */
    fun updateName(name: String) {
        if (editable && current.renamingId != null) mutable.value = current.copy(name = name, error = null)
    }

    /** 记录本次确认的影响数量。 */
    fun requestDelete(id: String) {
        if (!editable) return
        val tag = current.tags.find { it.id == id } ?: return
        mutable.value = current.copy(deleting = tag, renamingId = null, name = "", error = null)
    }

    /** 取消当前操作，不提交。 */
    fun dismiss() {
        if (editable) mutable.value = current.copy(deleting = null, renamingId = null, name = "", error = null)
    }

    /** 提交改名或删除。数量变化时等待用户再次确认。 */
    fun confirm() {
        val old = current
        if (!editable || old.readFailed || old.loading) return
        val deletion = old.deleting
        val id = deletion?.id ?: old.renamingId ?: return
        if (deletion == null && tagNameError(old.name) != null) {
            mutable.value = old.copy(error = TagError.InvalidName)
            return
        }
        mutable.value = old.copy(writing = true, error = null)
        session.write({
            if (deletion != null) repository().deleteTag(id, deletion.count)
            else repository().renameTag(id, old.name.trim())
        }) { result ->
            val next = current.copy(writing = false, error = result.error())
            mutable.value = when (result) {
                TagResult.Saved, TagResult.MissingTag -> next.copy(deleting = null, renamingId = null, name = "")
                is TagResult.CountChanged -> next.copy(deleting = deletion?.copy(count = result.count))
                else -> next
            }
        }
    }

    /** 终止订阅和写入。 */
    fun close() = session.close()
}
