package com.lazynotes.shared.tags

import com.lazynotes.shared.notes.TagRepository
import com.lazynotes.shared.notes.TagResult
import com.lazynotes.shared.trySuspend
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import org.cpf.kotlin.akinterop.annotation.KNExportClass

/**
 * 当前空间仍被使用的标签。
 * @property id 标签的稳定标识，用于选择与列表复用。
 * @property name 不含前缀井号的展示名称。
 * @property count 关联的已保存笔记数。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class TagItem internal constructor(val id: String, val name: String, val count: Int)

/** 用户操作失败的原因。读取故障另由 readFailed 表示。 */
@KNExportClass(exportAll = true)
enum class TagError { InvalidName, NameConflict, MissingTag, MissingNote, CountChanged, WriteFailed }

/** 每个页面独占一个观察任务，写入与观察随页面一同取消。 */
internal class TagSession(parent: CoroutineScope, private val source: suspend () -> TagRepository) {
    private val lifetime = SupervisorJob(parent.coroutineContext[Job])
    val scope = CoroutineScope(parent.coroutineContext + lifetime)
    private var observation: Job? = null

    /** 替换上次订阅。空列表表示没有标签，null 表示读取失败，取消订阅不回报失败。 */
    fun observe(receive: (List<TagItem>?) -> Unit) {
        observation?.cancel()
        observation = flow { emitAll(source().observeTags()) }
            .map { tags -> tags.map { TagItem(it.id, it.name, it.count) } }
            .catch {
                if (currentCoroutineContext().isActive) receive(null)
            }
            .onEach { tags ->
                if (currentCoroutineContext().isActive) receive(tags)
            }
            .launchIn(scope)
    }

    /** 业务结果原样交付，写入异常以 null 回报。会话取消后不再调用 [complete]。 */
    fun write(operation: suspend () -> TagResult, complete: (TagResult?) -> Unit) {
        scope.launch {
            val result = trySuspend { operation() }.getOrNull()
            if (isActive) complete(result)
        }
    }

    fun close() = lifetime.cancel()
}

internal fun TagResult?.error(): TagError? = when (this) {
    TagResult.Saved -> null
    TagResult.NameConflict -> TagError.NameConflict
    TagResult.MissingNote -> TagError.MissingNote
    TagResult.MissingTag -> TagError.MissingTag
    is TagResult.CountChanged -> TagError.CountChanged
    null -> TagError.WriteFailed
}
