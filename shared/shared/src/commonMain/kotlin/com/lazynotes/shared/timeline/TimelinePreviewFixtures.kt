package com.lazynotes.shared.timeline

/**
 * 供 Android `@Preview` 与 iOS `#Preview` 复用的纯内存虚构状态。
 * 不打开 Room 数据库，也不参与正式业务流程。
 */
object TimelinePreviewFixtures {
    private fun sampleRows(): List<NoteRow> = listOf(
        NoteRow(
            id = "preview-1",
            body = "周末骑车去湖边\n记得带相机 #户外",
            createdAtMs = 1_766_073_300_000L,
            timeLabel = "昨天 23:55",
        ),
        NoteRow(
            id = "preview-2",
            body = "早上买了手冲咖啡豆，味道不错。",
            createdAtMs = 1_766_106_600_000L,
            timeLabel = "09:10",
        ),
        NoteRow(
            id = "preview-3",
            body = "下午整理一下 v0.1 原生首页的细节。",
            createdAtMs = 1_766_106_720_000L,
            timeLabel = null,
        ),
    )

    /** 空时间线状态（T01）。 */
    fun empty(): TimelineState = TimelineState(loading = false)

    /** 含跨日时间头与合并时间标签的多条记录状态（T03）。 */
    fun populated(): TimelineState = TimelineState(
        rows = sampleRows(),
        loading = false,
    )

    /** 慢写入与手动重试的气泡预览。 */
    fun savingAndFailed(): TimelineState = TimelineState(
        rows = listOf(
            NoteRow("failed", "周末骑车去湖边，记得带相机。", 0, "09:10", SaveStatus.Failed),
            NoteRow("saving", "买咖啡豆", 1000, null, SaveStatus.Saving),
        ),
        loading = false,
    )

    /** 正在编辑第一条笔记的状态（T05）。 */
    fun editing(): TimelineState = TimelineState(
        rows = sampleRows(),
        loading = false,
        editingId = "preview-1",
    )

    /** 首次读取失败状态（T01）。 */
    fun readFailed(): TimelineState = TimelineState(
        loading = false,
        readFailed = true,
    )

    /** 删除确认弹窗状态（T06）。 */
    fun deleteConfirmation(): TimelineState = TimelineState(
        rows = sampleRows(),
        loading = false,
        confirmation = Confirmation(ConfirmationKind.Delete, "preview-2"),
    )

    /** 已有输入时切换编辑的放弃草稿确认弹窗状态（T05）。 */
    fun discardConfirmation(): TimelineState = TimelineState(
        rows = sampleRows(),
        loading = false,
        confirmation = Confirmation(ConfirmationKind.DiscardInput, "preview-1"),
    )
}
