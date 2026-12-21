package com.lazynotes.shared.notes

import kotlinx.coroutines.flow.Flow

/** 已提交的标签，改名不改变 ID。 */
internal data class Tag(val id: String, val name: String)

internal data class TagCount(val id: String, val name: String, val count: Int)

/** 已选标签必须按 ID 校验，避免删除后被旧面板按名称重新创建。 */
internal sealed interface TagChoice {
    data class Existing(val id: String) : TagChoice
    data class New(val name: String) : TagChoice
}

/** 业务冲突交由页面处理，数据库异常与协程取消继续上抛。 */
internal sealed interface TagResult {
    data object Saved : TagResult
    data object MissingNote : TagResult
    data object MissingTag : TagResult
    data object NameConflict : TagResult
    data class CountChanged(val count: Int) : TagResult
}

/** 管理全库标签。单条笔记的标签选择由 [NoteRepository.replaceTags] 保存。 */
internal interface TagRepository {
    /** 仅列出仍有关联的标签及实际笔记数。 */
    fun observeTags(): Flow<List<TagCount>>

    /** 保留稳定 ID，与其他标签重名时返回 [TagResult.NameConflict]。 */
    suspend fun renameTag(id: String, name: String): TagResult

    /** 在事务内复核用户确认的数量，数量变化时不删除。 */
    suspend fun deleteTag(id: String, expectedCount: Int): TagResult
}
