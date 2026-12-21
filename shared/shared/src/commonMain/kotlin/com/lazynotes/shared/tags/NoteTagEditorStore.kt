package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.NoteRepository
import com.lazynotes.shared.notes.TagChoice
import com.lazynotes.shared.notes.TagRepository
import com.lazynotes.shared.notes.TagResult
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.NoteTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive

/** 单条笔记的临时选择。新名称在保存前没有 ID。 */
@ConsistentCopyVisibility
data class NoteTagEditorState internal constructor(
    val selected: List<NoteTag>,
    val available: List<TagItem> = emptyList(),
    val loading: Boolean = true,
    val readFailed: Boolean = false,
    val writing: Boolean = false,
    val saved: Boolean = false,
    val error: TagError? = null,
)

/** 仅为已保存行打开一个编辑会话，主线程调用，不持有正文或首页草稿。 */
class NoteTagEditorStore internal constructor(
    parent: CoroutineScope,
    row: NoteRow,
    tags: suspend () -> TagRepository,
    private val notes: suspend () -> NoteRepository,
) {
    // 在创建会话协程前验证入口，避免无效行留下未关闭的子任务。
    init { require(row.canEditTags) }

    private val noteId = row.id
    private val session = TagSession(parent, tags)
    private val mutable = MutableStateFlow(NoteTagEditorState(row.tags))
    /** 保存完成后由页面关闭弹窗，首页以数据库观察结果为准。 */
    val state = mutable.asStateFlow()
    private val current get() = mutable.value
    private val editable get() = session.scope.isActive && !current.writing && !current.saved &&
        !current.readFailed && !current.loading && current.error != TagError.MissingNote

    /** 仅由最新候选列表派生，手动输入和待保存名称都按相同规则匹配。 */
    private var byName = emptyMap<String, TagItem>()

    init { observe() }

    private fun observe() = session.observe { tags ->
        if (tags == null) {
            mutable.value = current.copy(loading = false, readFailed = true)
        } else {
            val byId = tags.associateBy { it.id }
            byName = tags.associateBy { tagNameKey(it.name) }
            // 全局改名或其他页面新建后，以已有 ID 为准，避免同名候选重复显示。
            val removed = current.selected.any { it.id != null && it.id !in byId }
            val selected = current.selected.mapNotNull { item ->
                if (item.id != null) byId[item.id]?.let { NoteTag(it.id, it.name) }
                else byName[tagNameKey(item.name)]
                    ?.let { NoteTag(it.id, it.name) } ?: item
            }.distinctBy { tagNameKey(it.name) }
            mutable.value = current.copy(
                available = tags, selected = selected, loading = false, readFailed = false,
                error = if (removed) TagError.MissingTag else current.error,
            )
        }
    }

    /** 保留当前选择并恢复读取。 */
    fun retryRead() {
        if (!session.scope.isActive || !current.readFailed || current.loading) return
        mutable.value = current.copy(loading = true)
        observe()
    }

    /** 切换已有标签。 */
    fun toggleTag(id: String) {
        if (!editable) return
        val tag = current.available.find { it.id == id } ?: return
        val selected = current.selected
        val next = if (selected.any { it.id == id }) selected.filterNot { it.id == id }
            else selected + NoteTag(id, tag.name)
        mutable.value = current.copy(selected = next, error = null)
    }

    /** 添加手动名称，优先复用已有标签。 */
    fun addTag(name: String) {
        if (!editable) return
        if (tagNameError(name) != null) {
            mutable.value = current.copy(error = TagError.InvalidName)
            return
        }
        val key = tagNameKey(name)
        if (current.selected.any { tagNameKey(it.name) == key }) {
            mutable.value = current.copy(error = null)
            return
        }
        val match = byName[key]
        val tag = NoteTag(match?.id, match?.name ?: name.trim())
        mutable.value = current.copy(selected = current.selected + tag, error = null)
    }

    /** 移除尚未保存的新名称。 */
    fun removeNewTag(name: String) {
        if (editable) mutable.value = current.copy(
            selected = current.selected.filterNot { it.id == null && it.name == name }, error = null,
        )
    }

    /** 原子替换，失败保留选择供重试。 */
    fun save() {
        if (!editable) return
        val choices = current.selected.map { tag ->
            tag.id?.let { TagChoice.Existing(it) } ?: TagChoice.New(tag.name)
        }
        mutable.value = current.copy(writing = true, error = null)
        session.write({ notes().replaceTags(noteId, choices) }) { result ->
            mutable.value = current.copy(writing = false, saved = result == TagResult.Saved, error = result.error())
        }
    }

    /** 取消时直接关闭，不额外写入。 */
    fun close() = session.close()
}
