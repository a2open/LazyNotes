package com.lazynotes.shared.timeline

import com.lazynotes.shared.notes.NoteRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * 在 Store 的主线程作用域内执行写入并回报结果，数据库调度由仓储负责。
 * 写入完成后由 Store 根据最新快照更新页面，避免覆盖期间发生的查询和输入。
 */
internal class TimelineWriter(private val scope: CoroutineScope) {
    /** 每条新增独立计时，快速写入不显示进度，取消时不报告失败。 */
    fun insert(repo: NoteRepository, pending: PendingNote, onStatus: (String, SaveStatus) -> Unit) {
        scope.launch {
            val note = pending.note
            val progress = launch {
                delay(300.milliseconds)
                onStatus(note.id, SaveStatus.Saving)
            }
            val result = try {
                repo.insert(note, pending.names)
                SaveStatus.Saved
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                SaveStatus.Failed
            } finally {
                progress.cancel()
            }
            if (isActive) onStatus(note.id, result)
        }
    }

    /** 编辑和删除共用仓储的布尔返回值契约，区分目标缺失与存储异常。 */
    fun writeExisting(operation: suspend () -> Boolean, onResult: (TimelineError?) -> Unit) {
        scope.launch {
            val error = try {
                if (operation()) null else TimelineError.MissingNote
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                TimelineError.WriteFailed
            }
            if (isActive) onResult(error)
        }
    }
}
