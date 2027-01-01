package com.lazynotes.shared.search

import com.lazynotes.shared.ViewState
import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.timeline.NoteTag
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportField
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 已提交笔记的值快照。Android 将其声明为稳定类型，标签必须按显示顺序构建且发布后不可修改。 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class SearchResult internal constructor(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val tags: List<NoteTag>,
)

/**
 * 检索页当前生效条件与结果的不可变快照。
 * 结果区展示优先使用 [viewState] 与 [showReadErrorBanner]；日期输入不合法时 [dates] 保留上次有效区间。
 */
@KNExportClass
@ConsistentCopyVisibility
data class SearchState internal constructor(
    /** 当前生效的关键词筛选文本。 */
    @KNExportField
    val keyword: String = "",
    /** 当前生效的日期范围；用户输入不合法区间时保留上次有效值。 */
    @KNExportField
    val dates: SearchDates = SearchDates(),
    /** 最近一次输入的自定义日期范围不完整或起止倒置，提示 UI 显示校验文案。 */
    @KNExportField
    val invalidDates: Boolean = false,
    /** 全库候选标签列表，独立订阅自标签仓储。 */
    @KNExportField
    val availableTags: List<TagItem> = emptyList(),
    /** 当前勾选的标签筛选 ID 列表（按交集匹配）；与 [untagged] 互斥。 */
    @KNExportField
    val selectedIds: List<String> = emptyList(),
    /** 为 true 时仅筛选未分类（无标签）笔记，与 [selectedIds] 互斥。 */
    @KNExportField
    val untagged: Boolean = false,
    /** 最近一次成功查询的结果，按创建时间倒序；刷新期间可能对应上一个条件。 */
    @KNExportField
    val results: List<SearchResult> = emptyList(),
    /** 当前条件下的结果订阅尚未首次返回。 */
    @KNExportField
    val loading: Boolean = true,
    /** 结果订阅失败，保留上次成功结果供查看。 */
    @KNExportField
    val readFailed: Boolean = false,
    /** 标签列表独立订阅，失败时保留现有选择，重试时单独恢复订阅；结果为空时也不进入 Empty 态。 */
    @KNExportField
    val tagsFailed: Boolean = false,
    /** 本次会话是否收到过结果，零匹配也算成功，重置条件不清除此记录。 */
    val hasLoaded: Boolean = results.isNotEmpty() || (!loading && !readFailed),
) {
    /** 条件输入或标签刷新未替换结果时，鸿蒙可复用已转换的数组。 */
    @KNExportFunction
    fun sharesResultsWith(previous: SearchState): Boolean = results === previous.results

    /** 关键词和日期变化时复用未改变的候选标签。 */
    @KNExportFunction
    fun sharesTagsWith(previous: SearchState): Boolean = availableTags === previous.availableTags

    /** 仅选择变化时才需要重新转换已选 ID 数组。 */
    @KNExportFunction
    fun sharesSelectionWith(previous: SearchState): Boolean = selectedIds === previous.selectedIds

    /** 旧列表可滚动查看，当前查询成功后才允许定位笔记。 */
    @KNExportField
    val canSelectResult: Boolean get() = !loading && !readFailed

    /** 读取失败不能显示成零匹配。 */
    val isEmpty: Boolean get() = !loading && !readFailed && !tagsFailed && results.isEmpty()

    /** 检索结果区展示状态：已有旧结果时，读取异常仍保留列表；标签订阅失败时不判为空态。 */
    @KNExportField
    val viewState: ViewState
        get() = when {
            loading && !hasLoaded -> ViewState.Loading
            readFailed && results.isEmpty() -> ViewState.Failure
            // 刷新期间沿用上次空态，isEmpty 仍只表示本次查询已确认零匹配。
            results.isEmpty() && !tagsFailed -> ViewState.Empty
            else -> ViewState.Success
        }

    /** 已有旧结果但读取异常时，在结果区上方展示重试横幅。 */
    @KNExportField
    val showReadErrorBanner: Boolean get() = readFailed && results.isNotEmpty()
}
