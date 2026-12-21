package com.lazynotes.shared.notes

import kotlinx.coroutines.flow.Flow

/** 日期由调用方按本地日界转换为左闭右开的毫秒区间。 */
internal data class NoteQuery(
    val keyword: String = "",
    val fromMs: Long = Long.MIN_VALUE,
    val untilMs: Long? = null,
    val tagIds: Set<String> = emptySet(),
    val untagged: Boolean = false,
) {
    init {
        require(!untagged || tagIds.isEmpty())
        require(untilMs == null || untilMs > fromMs)
    }
}

/** 只观察已提交笔记，按创建时间和本地序号倒序返回完整标签。 */
internal interface NoteSearchRepository {
    fun search(query: NoteQuery): Flow<List<Note>>
}
