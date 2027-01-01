package com.lazynotes.shared.timeline

import com.lazynotes.shared.ViewState
import org.cpf.kotlin.akinterop.annotation.KNExportClass

/** 时间线页面的错误类型：读取失败、写入失败、目标笔记已不存在。 */
@KNExportClass(exportAll = true)
enum class TimelineError { ReadFailed, WriteFailed, MissingNote }

/** 放弃当前输入后要编辑的笔记 ID。 */
@KNExportClass(exportAll = true)
class Confirmation internal constructor(val id: String)

/** 新建笔记先静默等待，超过 300ms 才显示保存进度。 */
@KNExportClass(exportAll = true)
enum class SaveStatus { Pending, Saving, Saved, Failed }

/** 查询返回前只有名称，ID 为空时禁止按标签跳转。 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class NoteTag internal constructor(val id: String?, val name: String)

/** 滚动定位意图；使用枚举确保 Kotlin 与 SKIE 均可进行穷尽分支检查。 */
@KNExportClass(exportAll = true)
enum class ScrollMode {
    /** 滚到末尾（首屏或新建发送）：靠底对齐、不高亮、目标缺失静默忽略。 */
    Tail,

    /** 定位既有笔记：靠上保留上下文、短暂高亮、目标缺失提示不存在。 */
    Locate,
}

/** 滚动目标，[id] 为目标笔记 ID，[mode] 决定对齐与高亮行为。 */
@KNExportClass(exportAll = true)
class ScrollRequest internal constructor(val id: String, val mode: ScrollMode)

/** 供 UI 渲染的单条时间线记录；[timeLabel] 为 null 表示与上一条合并隐藏时间头。 */
@KNExportClass(exportAll = true)
class NoteRow internal constructor(
    val id: String,
    val body: String,
    val createdAtMs: Long,
    val timeLabel: String?,
    val saveStatus: SaveStatus = SaveStatus.Saved,
    val tags: List<NoteTag> = emptyList(),
    /** 本地已保存但云端上传失败，重试不能再次新增笔记。 */
    val syncFailed: Boolean = false,
) {
    /** 读取异常时仍可长按复制正文，写操作另由页面的 canWrite 控制。 */
    val canShowMenu: Boolean get() = saveStatus == SaveStatus.Saved || saveStatus == SaveStatus.Failed

    /** 写入成功可能早于 Room 回传标签 ID，身份补齐后才能打开标签编辑器。 */
    val canEditTags: Boolean get() = saveStatus == SaveStatus.Saved && tags.all { it.id != null }
}

/**
 * 时间线页面的不可变快照状态；仅允许由 `TimelineStore` 内部创建和更新。
 * 主内容区展示优先使用 [viewState] 与 [showReadErrorBanner]。
 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class TimelineState internal constructor(
    /** 当前时间线展示行（含已入库记录与尚未入库的临时新建气泡，按创建时间升序）。 */
    val rows: List<NoteRow> = emptyList(),
    /** 首次读取或失败后重试订阅尚未完成。 */
    val loading: Boolean = true,
    /** 非空表示当前处于编辑既有笔记模式，为空表示新建模式。 */
    val editingId: String? = null,
    /** 编辑和删除独占输入区，新建笔记独立更新行状态。 */
    val writing: Boolean = false,
    /** 切换编辑前等待用户确认放弃草稿，空值表示无弹窗。 */
    val confirmation: Confirmation? = null,
    /** 读取错误与操作错误分开保存，避免读取恢复时误清写入失败状态。 */
    internal val readFailed: Boolean = false,
    internal val actionError: TimelineError? = null,
    /** 一次性滚动目标，UI 发起定位后需调用 `acknowledgeScroll` 确认清除。 */
    val scrollRequest: ScrollRequest? = null,
    /** 搜索结果可见后短暂高亮，独立于正文编辑。 */
    val highlightedId: String? = null,
) {
    /** 当前可执行定位的滚动请求；[ScrollMode.Locate] 在加载中或读取失败时暂缓消费。 */
    val readyScrollRequest: ScrollRequest?
        get() = scrollRequest?.takeUnless { it.mode == ScrollMode.Locate && (loading || readFailed) }

    /** 读取失败优先展示。读取恢复后仍可看到期间发生的操作错误。 */
    val error: TimelineError? get() = if (readFailed) TimelineError.ReadFailed else actionError

    /** 控制本地写入（含重试保存）。提交前还需校验草稿，云端同步重试由账号层管理。 */
    val canWrite: Boolean
        get() = !loading && !readFailed &&
            !writing && confirmation == null

    /** 仅在加载完成且读取成功时，空列表才视为真正的空态。 */
    val isEmpty: Boolean get() = rows.isEmpty() && !loading && !readFailed

    /** 主内容区展示状态：已有记录时，刷新中或读取失败仍维持列表可见。 */
    val viewState: ViewState
        get() = when {
            loading && rows.isEmpty() -> ViewState.Loading
            readFailed && rows.isEmpty() -> ViewState.Failure
            isEmpty -> ViewState.Empty
            else -> ViewState.Success
        }

    /** 已有旧记录但读取异常时，在内容区上方展示重试横幅。 */
    val showReadErrorBanner: Boolean get() = readFailed && rows.isNotEmpty()

    /** 两份快照共用同一组不可变行时，Swift 和 ArkTS 可复用已转换的数组。 */
    fun sharesRowsWith(previous: TimelineState): Boolean = rows === previous.rows
}
