package com.lazynotes.shared.tags

/** 共享输入规则，实时预览与提交复用同一校验路径。 */
object TagInputRules {
    /** 编辑保留字面量，新建按实际入库正文和去重标签计数。 */
    fun validate(input: String, editing: Boolean): NoteInputStatus = prepare(input, editing).status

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

// 纯标签输入也保留去重结果，供输入栏提示超限。
private fun extractTags(input: String): ParsedNote {
    if ('#' !in input) return ParsedNote(input, emptyList())

    val body = StringBuilder()
    val names = linkedMapOf<String, String>()
    var index = 0
    while (index < input.length) {
        // 以原始输入判断边界，防止删除标签后把相邻的井号误判为新标签。
        val startsTag = input[index] == '#' && (index == 0 || input[index - 1].isWhitespace()) &&
            index + 1 < input.length && !input[index + 1].isTagBoundary()
        if (!startsTag) {
            body.append(input[index++])
            continue
        }

        val start = ++index
        while (index < input.length && !input[index].isTagBoundary()) index++
        val name = input.substring(start, index)
        val key = tagNameKey(name)
        if (key !in names) names[key] = name

        // 优先移除前方一个分隔符。行首连续标签则依次消费后方分隔符。
        if (body.lastOrNull()?.isHorizontalSpace() == true) {
            body.deleteAt(body.lastIndex)
        } else if (input.getOrNull(index)?.isHorizontalSpace() == true) {
            index++
        }
    }
    return ParsedNote(body.toString(), names.values.toList())
}
