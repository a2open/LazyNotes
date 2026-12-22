package com.lazynotes.shared.search

import com.lazynotes.shared.tags.TagItem
import com.lazynotes.shared.timeline.NoteTag

/**
 * 供 Android `@Preview` 与 iOS `#Preview` 复用的组合检索虚构状态。
 * 不打开 Room 数据库，也不参与正式业务流程。
 */
object SearchPreviewFixtures {
    private fun sampleTags(): List<TagItem> = listOf(
        TagItem("tag-1", "工作", 5),
        TagItem("tag-2", "灵感", 3),
        TagItem("tag-3", "户外骑行路线规划超长标签", 2),
    )

    private fun sampleResults(): List<SearchResult> = listOf(
        SearchResult(
            id = "note-b",
            body = "Bike 预算清单：头盔、尾灯、水壶架与补胎工具。",
            createdAtMs = 1_766_106_720_000L,
            tags = listOf(NoteTag("tag-1", "工作")),
        ),
        SearchResult(
            id = "note-a",
            body = "Bike 路线规划：沿湖绿道 35 公里，中途在驿站休整并拍照记录。",
            createdAtMs = 1_766_073_300_000L,
            tags = buildList {
                add(NoteTag("tag-1", "工作"))
                add(NoteTag("tag-2", "灵感"))
            },
        ),
    )

    /** 关键词与多标签组合命中的状态。 */
    fun populated(): SearchState = SearchState(
        keyword = "Bike",
        dates = SearchDates(SearchPeriod.LastWeek),
        availableTags = sampleTags(),
        selectedIds = listOf("tag-1", "tag-2"),
        results = sampleResults(),
        loading = false,
    )

    /** 新关键词等待返回，旧列表保持可见。 */
    fun refreshing(): SearchState = populated().copy(keyword = "公园", loading = true)

    /** 新查询失败，旧列表上方显示重试提示。 */
    fun refreshFailed(): SearchState = refreshing().copy(loading = false, readFailed = true)

    /** 无匹配结果的状态。 */
    fun empty(): SearchState = SearchState(
        keyword = "不存在的关键词",
        dates = SearchDates(SearchPeriod.Today),
        availableTags = sampleTags(),
        selectedIds = listOf("tag-1"),
        results = emptyList(),
        loading = false,
    )

    /** 自定义日期逆序无效的状态。 */
    fun invalidDates(): SearchState = SearchState(
        dates = SearchDates(
            period = SearchPeriod.Custom,
            start = SearchDay(2026, 12, 21),
            end = SearchDay(2026, 12, 18),
        ),
        invalidDates = true,
        availableTags = sampleTags(),
        results = sampleResults(),
        loading = false,
    )

    /** 筛选未分类笔记的状态。 */
    fun untagged(): SearchState = SearchState(
        availableTags = sampleTags(),
        untagged = true,
        results = listOf(
            SearchResult(
                id = "note-c",
                body = "清单：整理旧笔记并补充分类标签。",
                createdAtMs = 1_766_110_000_000L,
                tags = emptyList(),
            ),
        ),
        loading = false,
    )

    /** 读取失败的状态。 */
    fun readFailed(): SearchState = SearchState(
        availableTags = sampleTags(),
        loading = false,
        readFailed = true,
    )
}
