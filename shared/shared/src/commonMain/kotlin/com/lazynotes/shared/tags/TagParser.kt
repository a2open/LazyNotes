package com.lazynotes.shared.tags

/** 供双端输入栏判定新建输入是否包含标签之外的有效正文，不修改状态。 */
object TagInputRules {
    /** 仅用于新建模式；编辑模式不解析标签，无需调用。 */
    fun hasNoteBody(input: String): Boolean = parseNewNote(input) != null
}

/** 一次新建提交的解析结果，标签保留首次出现的拼写与顺序。 */
internal data class ParsedNote(val body: String, val tagNames: List<String>)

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
internal fun parseNewNote(input: String): ParsedNote? {
    if (input.isBlank()) return null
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
    if (body.isBlank()) return null
    return ParsedNote(body.toString(), names.values.toList())
}
