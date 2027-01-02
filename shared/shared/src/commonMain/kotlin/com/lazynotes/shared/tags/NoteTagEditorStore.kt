package com.lazynotes.shared.tags

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.notes.NoteRepository
import com.lazynotes.shared.notes.TagChoice
import com.lazynotes.shared.notes.TagRepository
import com.lazynotes.shared.notes.TagResult
import com.lazynotes.shared.trySuspend
import com.lazynotes.shared.timeline.NoteTag
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/**
 * 单条笔记标签编辑器的不可变快照。
 * 主内容区展示优先使用 [viewState]；`selectedTags` 中 `id == null` 表示尚未保存的新标签名。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class NoteTagEditorState internal constructor(
    /** 当前面板中已勾选的标签；`id == null` 为待新建名称，保存成功后才分配 ID。 */
    val selectedTags: List<NoteTag>,
    /** 全库可选的已有标签列表。 */
    val availableTags: List<TagItem> = emptyList(),
    /** 首次读取目标笔记标签或候选标签流尚未完成；恢复重试时也会置为 true。 */
    val loading: Boolean = true,
    /** 目标笔记标签或候选标签流读取失败，需通过 `retryRead()` 恢复。 */
    val readFailed: Boolean = false,
    /** 正在提交标签替换事务；为 true 时禁止编辑与关闭面板。 */
    val writing: Boolean = false,
    /** 标签替换已成功保存，UI 据此关闭当前单次会话面板。 */
    val saved: Boolean = false,
    /** 最近一次操作错误（含名称非法、重名/状态变化、笔记缺失或写入失败）；与 [readFailed] 相互独立。 */
    val error: TagError? = null,
) {
    /** 已选标签在加入与候选刷新时完成去重，超限只阻止保存。 */
    val tooManyTags get() = selectedTags.size > tagLimit

    /** 选择变化时复用鸿蒙端已读取的候选数组。 */
    fun sharesAvailableTagsWith(previous: NoteTagEditorState): Boolean =
        availableTags === previous.availableTags

    /** 单条笔记的标签上限。 */
    val tagLimit get() = MAX_NOTE_TAGS

    /** 标签选择区展示状态：暂无已有标签时仍可新建标签，不进入空态。 */
    val viewState: ViewState
        get() = when {
            loading -> ViewState.Loading
            readFailed -> ViewState.Failure
            else -> ViewState.Success
        }
}

/** 按 [noteId] 打开的标签编辑会话，主线程调用，不依赖首页列表行对象或首页草稿。 */
@KNExportClass
class NoteTagEditorStore internal constructor(
    parent: CoroutineScope,
    private val noteId: String,
    tags: suspend () -> TagRepository,
    private val notes: suspend () -> NoteRepository,
) {
    private val session = TagSession(parent, tags)
    internal val scope get() = session.scope
    private val mutable = MutableStateFlow(NoteTagEditorState(emptyList()))

    /** 保存完成后由页面关闭弹窗，首页以数据库观察结果为准。 */
    val state = mutable.asStateFlow()

    /** 当前最新不可变快照。 */
    @KNExportField
    val snapshot: NoteTagEditorState get() = mutable.value
    private val current get() = mutable.value
    private val editable
        get() = session.scope.isActive && !current.writing && !current.saved &&
            !current.readFailed && !current.loading && current.error != TagError.MissingNote

    /** 仅由最新候选列表派生，手动输入和待保存名称都按相同规则匹配。 */
    private var byName = emptyMap<String, TagItem>()
    private var initialLoaded = false

    init {
        observe()
    }

    private fun observe() {
        // 首次载入先读单条笔记标签，成功后再订阅候选流；恢复断流时保留用户未保存的选择。
        if (initialLoaded) {
            observeAvailableTags()
            return
        }
        session.scope.launch {
            val loaded = trySuspend { notes().noteTags(noteId) }
                .getOrElse {
                    if (isActive) mutable.value = current.copy(loading = false, readFailed = true)
                    return@launch
                }
            if (!isActive) return@launch
            if (loaded == null) {
                // 笔记已不存在，不再浪费一次候选标签流订阅。
                mutable.value =
                    current.copy(loading = false, readFailed = false, error = TagError.MissingNote)
                return@launch
            }
            initialLoaded = true
            // 保持 loading = true，等候选标签流首次返回再一起展示，避免闪现“暂无可选标签”。
            mutable.value = current.copy(selectedTags = loaded.map { NoteTag(it.id, it.name) })
            observeAvailableTags()
        }
    }

    private fun observeAvailableTags() = session.observe { tags ->
        if (tags == null) {
            mutable.value = current.copy(loading = false, readFailed = true)
            return@observe
        }
        byName = tags.associateBy { tagNameKey(it.name) }
        val (selected, removed) = reconcileSelection(current.selectedTags, tags)
        mutable.value = current.copy(
            availableTags = tags,
            selectedTags = selected,
            loading = false,
            readFailed = false,
            error = if (removed) TagError.MissingTag else current.error,
        )
    }

    private fun reconcileSelection(
        selected: List<NoteTag>,
        tags: List<TagItem>
    ): Pair<List<NoteTag>, Boolean> {
        val byId = tags.associateBy { it.id }
        // 全局改名或其他页面新建后，以已有 ID 为准，避免同名候选重复显示。
        val removed = selected.any { it.id != null && it.id !in byId }
        val next = selected.mapNotNull { item ->
            if (item.id != null) byId[item.id]?.let { NoteTag(it.id, it.name) }
            else byName[tagNameKey(item.name)]?.let { NoteTag(it.id, it.name) } ?: item
        }.distinctBy { tagNameKey(it.name) }
        return next to removed
    }

    /** 保留当前选择并恢复读取。 */
    @KNExportFunction
    fun retryRead() {
        if (!session.scope.isActive || !current.readFailed || current.loading) return
        mutable.value = current.copy(loading = true)
        observe()
    }

    /** 切换已有标签。 */
    @KNExportFunction
    fun toggleTag(id: String) {
        if (!editable) return
        val tag = current.availableTags.find { it.id == id } ?: return
        val selected = current.selectedTags
        val next = if (selected.any { it.id == id }) selected.filterNot { it.id == id }
        else selected + NoteTag(id, tag.name)
        mutable.value = current.copy(selectedTags = next, error = null)
    }

    /**
     * 添加手动名称，优先复用已有标签。
     * 返回 true 表示名称合法并已被接纳（含已在选中列表中的去重场景），调用方可据此清空输入。
     */
    @KNExportFunction
    fun addTag(name: String): Boolean {
        if (!editable) return false
        if (tagNameError(name) != null) {
            mutable.value = current.copy(error = TagError.InvalidName)
            return false
        }
        val key = tagNameKey(name)
        if (current.selectedTags.any { tagNameKey(it.name) == key }) {
            mutable.value = current.copy(error = null)
            return true
        }
        val match = byName[key]
        val tag = NoteTag(match?.id, match?.name ?: name.trimTagName())
        mutable.value = current.copy(selectedTags = current.selectedTags + tag, error = null)
        return true
    }

    /** 移除尚未保存的新名称。 */
    @KNExportFunction
    fun removeNewTag(name: String) {
        if (editable) mutable.value = current.copy(
            selectedTags = current.selectedTags.filterNot { it.id == null && it.name == name },
            error = null,
        )
    }

    /** 原子替换，失败保留选择供重试。 */
    @KNExportFunction
    fun save() {
        if (!editable || current.tooManyTags) return
        val choices = current.selectedTags.map { tag ->
            tag.id?.let { TagChoice.Existing(it) } ?: TagChoice.New(tag.name)
        }
        mutable.value = current.copy(writing = true, error = null)
        session.write({ notes().replaceTags(noteId, choices) }) { result ->
            mutable.value = current.copy(
                writing = false,
                saved = result == TagResult.Saved,
                error = result.error()
            )
        }
    }

    /** 取消时直接关闭，不额外写入。 */
    @KNExportFunction
    fun close() = session.close()
}
