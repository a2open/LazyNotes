package com.lazynotes.shared.search

import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.timeline.NoteTag

/** 结果只携带已提交的笔记与完整标签，不缓存时间线下标。 */
class SearchResult internal constructor(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val tags: List<NoteTag>,
)

/** 当前生效条件与结果。日期输入不合法时保留上次有效日期。 */
@ConsistentCopyVisibility
data class SearchState internal constructor(
    val keyword: String = "",
    val dates: SearchDates = SearchDates(),
    val invalidDates: Boolean = false,
    val tags: List<TagItem> = emptyList(),
    val selectedIds: List<String> = emptyList(),
    val untagged: Boolean = false,
    /** 已移除失效的筛选 ID，页面提示后调用 dismissRemovedTag。 */
    val removedTag: Boolean = false,
    val results: List<SearchResult> = emptyList(),
    val loading: Boolean = true,
    /** 结果订阅失败，同条件重试期间保留上次成功结果。 */
    val readFailed: Boolean = false,
    /** 标签列表独立订阅，失败时保留现有选择，重试时单独恢复订阅。 */
    val tagsFailed: Boolean = false,
) {
    /** 读取失败不能显示成零匹配。 */
    val isEmpty: Boolean get() = !loading && !readFailed && !tagsFailed && results.isEmpty()
}
