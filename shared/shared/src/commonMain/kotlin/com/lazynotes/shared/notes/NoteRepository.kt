package com.lazynotes.shared.notes

import kotlinx.coroutines.flow.Flow

/** 共享层笔记业务模型，与 Room 实体解耦；[createdAtMs] 创建后不变，编辑仅更新 [updatedAtMs]。 */
internal data class Note(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val updatedAtMs: Long = createdAtMs,
    val tags: List<Tag> = emptyList(),
)

/** 笔记仓储契约：存储异常与协程取消均原样上抛，不静默吞错或补插。 */
internal interface NoteRepository {
    /** 订阅按创建时间升序排列的完整时间线。 */
    fun observeTimeline(): Flow<List<Note>>

    /** 游客和不支持云同步的仓储没有失败标记。 */
    fun observeFailedNotes(): Flow<Set<String>> = kotlinx.coroutines.flow.flowOf(emptySet())

    /**
     * 一次提交正文和有序标签名，默认不添加标签。仓储不解析正文中的井号。
     * 新建时 note.tags 必须为空，已提交的标签 ID 不能作为新建输入。
     * 解析出的名称通过 [tagNames] 传入。无有效正文、非法名称、正文或去重标签超限及重复笔记 ID 均抛出异常。
     */
    suspend fun insert(note: Note, tagNames: List<String> = emptyList())

    /** 按 `id` 读取当前已保存的有序标签；目标不存在返回 null，未分类返回空列表。 */
    suspend fun noteTags(id: String): List<Tag>?

    /** 按选择顺序替换单条笔记的全部标签，空集合表示未分类。 */
    suspend fun replaceTags(noteId: String, choices: List<TagChoice>): TagResult

    /** 按 `id` 修改正文与更新时间；目标不存在返回 false。 */
    suspend fun edit(id: String, body: String, updatedAtMs: Long): Boolean

    /** 按 `id` 物理删除；目标不存在返回 false。 */
    suspend fun delete(id: String): Boolean
}
