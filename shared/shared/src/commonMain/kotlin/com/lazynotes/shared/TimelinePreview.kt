package com.lazynotes.shared

/** 编译联调使用的不可变快照。仅在内存中创建，不写入用户的时间线。 */
class TimelineSnapshot internal constructor(
    val title: String,
    val noteId: String,
    val text: String,
)

object TimelinePreview {
    fun snapshot(): TimelineSnapshot = TimelineSnapshot(
        title = "懒人笔记",
        noteId = "demo-001",
        text = "周末骑车去湖边，记得带上相机。",
    )
}
