package com.lazynotes.shared.tags

/** 共享输入规则，实时预览与提交复用同一校验路径。 */
object TagInputRules {
    /** 编辑保留字面量，新建按实际入库正文和去重标签计数。 */
    fun validate(input: String, editing: Boolean): NoteInputStatus = prepare(input, editing).status

    /**
     * 仅新建时将 `#词` 提取为标签。编辑时只修改正文，标签关联由标签面板单独管理，
     * 因此 `#词` 原样保留并计入正文字数，避免保存时误删用户输入的文字。
     * 编辑分支的空列表表示本次未提取标签，已有标签及其顺序保持不变。
     */
    internal fun prepare(input: String, editing: Boolean): ParsedNote =
        if (editing) ParsedNote(input, emptyList()) else extractTags(input)

    /** 仅用于新建模式；编辑模式不解析标签，无需调用。 */
    fun hasNoteBody(input: String): Boolean = parseNewNote(input) != null
}

/** 一次新建提交的解析结果，标签保留首次出现的拼写与顺序。 */
internal data class ParsedNote(val body: String, val tagNames: List<String>) {
    val status get() = NoteInputStatus(graphemeCount(body), tagNames.size, body.isNotBlank())
}

/** 输入快照的计数与提交资格，超限时保留完整原文。 */
class NoteInputStatus internal constructor(
    /** 提取标签后的扩展字素簇数。 */
    val bodyCount: Int,
    /** 新建时去重后的标签数，正文编辑时为零。 */
    val tagCount: Int,
    /** 是否含非空白正文。 */
    val hasBody: Boolean,
) {
    /** 正文上限，空格与换行也计入。 */
    val bodyLimit = 1000
    /** 单条笔记允许的标签数。 */
    val tagLimit = MAX_NOTE_TAGS
    /** 调整到上限还需移除的字数。 */
    val excess = (bodyCount - bodyLimit).coerceAtLeast(0)
    /** 标签超限时仍允许修改输入。 */
    val tooManyTags = tagCount > tagLimit
    /** 仅代表内容有效，页面还需判断是否可写。 */
    val canSubmit = hasBody && excess == 0 && !tooManyTags
}

internal const val MAX_NOTE_TAGS = 9

/** 供手动创建和改名区分空名称与非法字符。 */
internal enum class TagNameError { Empty, InvalidCharacter }

private fun Char.isTagBoundary() = isWhitespace() || this in "#，。！？、,!?"

private fun Char.isHorizontalSpace() = this == ' ' || this == '\t' || category == CharCategory.SPACE_SEPARATOR

/** 手动输入允许首尾空白，保存显示名时也应去掉首尾空白。 */
internal fun tagNameError(input: String): TagNameError? {
    val name = input.trim()
    return when {
        name.isEmpty() -> TagNameError.Empty
        name.any { it.isTagBoundary() } -> TagNameError.InvalidCharacter
        else -> null
    }
}

/** 提取、手动录入与仓储共用的比较键，不随设备语言切换。 */
internal fun tagNameKey(name: String): String = name.trim().lowercase().uppercase()

/** 仅解析新建输入。剩余正文为空白时返回 null，编辑与迁移不得调用。 */
internal fun parseNewNote(input: String): ParsedNote? =
    extractTags(input).takeIf { it.body.isNotBlank() }

/**
 * 从新建笔记中提取标签，按首次出现的顺序和拼写返回去重结果。
 * 例如 `计划 #Work #work，明天继续` 的正文为 `计划，明天继续`，标签只有 `Work`。
 * 纯标签输入也保留标签计数，供输入栏提示超限。提交时由 [parseNewNote] 排除空白正文。
 */
private fun extractTags(input: String): ParsedNote {
    if ('#' !in input) return ParsedNote(input, emptyList())

    val body = StringBuilder()
    val names = linkedMapOf<String, String>()
    var index = 0
    while (index < input.length) {
        // # 必须位于输入开头或空白之后，且后面紧跟有效名称。C#、abc#词、## 都保留在正文中。
        // 始终检查原文中的前一个字符，因此「正文 #一#二」只提取「一」，正文为「正文#二」。
        val startsTag = input[index] == '#' && (index == 0 || input[index - 1].isWhitespace()) &&
            index + 1 < input.length && !input[index + 1].isTagBoundary()
        if (!startsTag) {
            body.append(input[index++])
            continue
        }

        // 跳过 #，遇到空白、下一个 # 或指定标点时停止。边界字符不计入名称，留给后续处理。
        val start = ++index
        while (index < input.length && !input[index].isTagBoundary()) index++
        val name = input.substring(start, index)
        // 比较键只用于忽略大小写去重。重复标签仍从正文移除，但不覆盖首次拼写。
        val key = tagNameKey(name)
        if (key !in names) names[key] = name

        // 每个标签最多带走一个水平空白，优先取已拼接正文的末尾，其次取标签后方。
        // 不做整体 trim，以保留换行、缩进和其余空格。
        if (body.lastOrNull()?.isHorizontalSpace() == true) {
            body.deleteAt(body.lastIndex)
        } else if (input.getOrNull(index)?.isHorizontalSpace() == true) {
            index++
        }
    }
    return ParsedNote(body.toString(), names.values.toList())
}
