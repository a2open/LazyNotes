package com.lazynotes.shared.tags

/** 共享输入规则，实时预览与提交复用同一校验路径。 */
object TagInputRules {
    /** 编辑保留字面量，新建按实际入库正文和去重标签计数。 */
    fun validate(input: String, editing: Boolean): NoteInputStatus =
        if (editing) NoteInputStatus(input, emptyList()) else extractTags(input).status

    /** 仅用于新建模式；编辑模式不解析标签，无需调用。 */
    fun hasNoteBody(input: String): Boolean = extractTags(input).body.hasNoteContent()
}

/** 一次新建提交的解析结果，标签保留首次出现的拼写与顺序。 */
internal data class ParsedNote(val body: String, val tagNames: List<String>) {
    val status get() = NoteInputStatus(body, tagNames)
}

/** 输入快照的计数与提交资格，超限时保留完整原文。 */
class NoteInputStatus internal constructor(body: String, tagNames: List<String>) {
    /** 提取标签后的扩展字素簇数。 */
    val bodyCount = graphemeCount(body)

    /** 新建时去重后的标签数，正文编辑时为零。 */
    val tagCount = tagNames.size

    /** 正文至少含一个空白和 U+FEFF 之外的字符。 */
    val hasBody = body.hasNoteContent()

    /** 正文只有空白和不可见的 U+FEFF，提示补充正文，区别于空输入和纯标签。 */
    val hasInvisibleBody = !hasBody && '\uFEFF' in body

    /** 新建时标签内含不可见字符，整次提交无效；编辑不解析标签。 */
    val hasInvalidTag = tagNames.any { !it.isValidTagName() }

    /** 正文上限，空格与换行也计入。 */
    val bodyLimit = MAX_NOTE_BODY

    /** 单条笔记允许的标签数。 */
    val tagLimit = MAX_NOTE_TAGS

    /** 调整到上限还需移除的字数。 */
    val excess = (bodyCount - bodyLimit).coerceAtLeast(0)

    /** 标签超限时仍允许修改输入。 */
    val tooManyTags = tagCount > tagLimit

    /** 仅代表内容有效，页面还需判断是否可写。 */
    val canSubmit = hasBody && !hasInvalidTag && excess == 0 && !tooManyTags
}

private const val MAX_NOTE_BODY = 1000
internal const val MAX_NOTE_TAGS = 9

// 与 syncPush 保持一致：Unicode White_Space 加 U+001C–U+001F，避免各平台空白定义不同。
private fun Char.isNoteSpace(): Boolean = when (this) {
    in '\t'..'\r', in '\u001C'..' ', '\u0085', '\u00A0', '\u1680', in '\u2000'..'\u200A',
    '\u2028', '\u2029', '\u202F', '\u205F', '\u3000'
        -> true

    else -> false
}

private fun String.hasNoteContent() = any { !it.isNoteSpace() && it != '\uFEFF' }

/** 编辑与仓储校验字面正文。UTF-16 长度未超限时，无需再逐个切分字素。 */
internal fun String.isValidNoteBody() = hasNoteContent() &&
    (length <= MAX_NOTE_BODY || graphemeCount(this) <= MAX_NOTE_BODY)

/** 供手动创建和改名区分空名称与非法字符。 */
internal enum class TagNameError { Empty, InvalidCharacter }

// U+FEFF 不是分隔符。保留整个异常名称交给校验，不能把 #wo<U+FEFF>rk 截成 #wo。
private fun Char.isTagBoundary() = isNoteSpace() || this in "#，。！？、,!?"

private fun Char.isHorizontalSpace() = this == '\t' || category == CharCategory.SPACE_SEPARATOR

/** 提取后的名称和云端载荷须直接合规，不能通过截断或去掉首尾字符修复。 */
internal fun String.isValidTagName() = isNotEmpty() && none { it.isTagBoundary() || it == '\uFEFF' }

/** 手动输入允许首尾空白，保存显示名时也应去掉首尾空白。 */
internal fun String.trimTagName() = trim { it.isNoteSpace() }

internal fun tagNameError(input: String): TagNameError? {
    val name = input.trimTagName()
    return when {
        name.isEmpty() -> TagNameError.Empty
        !name.isValidTagName() -> TagNameError.InvalidCharacter
        else -> null
    }
}

/** 提取、手动录入与仓储共用的比较键，不随设备语言切换。 */
internal fun tagNameKey(name: String): String = name.trimTagName().lowercase().uppercase()

/** 仅解析新建输入。校验失败或超限时返回 null，编辑与迁移不得调用。 */
internal fun parseNewNote(input: String): ParsedNote? =
    extractTags(input).takeIf { it.status.canSubmit }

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
        val startsTag = input[index] == '#' && (index == 0 || input[index - 1].isNoteSpace()) &&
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
