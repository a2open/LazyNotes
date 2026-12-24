package com.lazynotes.shared.notes

import kotlinx.coroutines.flow.Flow

/** 当前空间的已保存笔记数与有效标签数，供个人主页实时展示。 */
internal data class SpaceCounts(
    val noteCount: Int = 0,
    val tagCount: Int = 0,
)

/** 个人主页统计订阅契约，异常向上抛出由页面状态决定降级与重试。 */
internal interface ProfileStatsRepository {
    /** 订阅当前空间的笔记数与标签数变化。 */
    fun observeCounts(): Flow<SpaceCounts>
}
