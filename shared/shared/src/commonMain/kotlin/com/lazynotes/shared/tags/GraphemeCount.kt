package com.lazynotes.shared.tags

/**
 * 按 Unicode 17 UAX #29 统计扩展字素簇。两端共用属性表，不依赖系统 ICU 版本。
 * 从左到右检查每个码点前的边界，只有开始新字素簇时才计数。
 */
internal fun graphemeCount(text: String): Int {
    var count = 0
    var index = 0
    // 用控制字符模拟文本起点，确保首个码点即使是组合符也单独起簇。
    var previous = GCB_CONTROL
    var regionalRun = 0
    var pictograph = false
    var afterEmojiJoiner = false
    var indic = INCB_NONE
    while (index < text.length) {
        // Kotlin 按 UTF-16 单元索引，先合并有效代理对，再用完整码点查属性。
        val first = text[index++]
        val code =
            if (first.isHighSurrogate() && index < text.length && text[index].isLowSurrogate()) {
                0x10000 + ((first.code - 0xD800) shl 10) + text[index++].code - 0xDC00
            } else first.code
        val flags = graphemeProperties(code)
        val current = flags and GCB_MASK
        val conjunct = flags and INCB_MASK
        val emoji = flags and EXTENDED_PICTOGRAPHIC != 0
        val joins = when {
            // GB3–GB5：CRLF 合为一次换行，其他控制字符前后都断开，优先于组合规则。
            previous == GCB_CR && current == GCB_LF -> true
            previous in GCB_CR..GCB_CONTROL || current in GCB_CR..GCB_CONTROL -> false
            // GB6–GB8：韩文首音、元音、尾音及预组音节按音节结构连接。
            previous == GCB_L && (current == GCB_L || current == GCB_V || current in GCB_LV..GCB_LVT) -> true
            (previous == GCB_LV || previous == GCB_V) && (current == GCB_V || current == GCB_T) -> true
            (previous == GCB_LVT || previous == GCB_T) && current == GCB_T -> true
            // GB9–GB9b：组合符、零宽连接符和间距标记向前附着，前置符向后附着。
            current == GCB_EXTEND || current == GCB_ZWJ || current == GCB_SPACINGMARK -> true
            previous == GCB_PREPEND -> true
            // GB9c：印度文字的两个辅音之间须有连接符，允许夹杂扩展标记。
            indic == INCB_LINKER && conjunct == INCB_CONSONANT -> true
            // GB11：扩展象形字符后可带肤色等修饰符，再通过零宽连接符接下一个象形字符。
            afterEmojiJoiner && emoji -> true
            // GB12–GB13、GB999：连续区域指示符从左向右两两配对，其他情况默认断开。
            else -> current == GCB_REGIONAL_INDICATOR && regionalRun % 2 == 1
        }
        if (!joins) count++

        // 保留规则所需的左侧上下文，连续组合符和区域旗帜无需回溯。
        regionalRun = if (current == GCB_REGIONAL_INDICATOR) regionalRun + 1 else 0
        // 必须先读取上一步的象形字符状态，处理当前连接符后该状态会被清除。
        afterEmojiJoiner = pictograph && current == GCB_ZWJ
        pictograph = emoji || (pictograph && current == GCB_EXTEND)
        indic = when (conjunct) {
            INCB_CONSONANT -> INCB_CONSONANT
            INCB_EXTEND -> indic
            INCB_LINKER -> if (indic != INCB_NONE) INCB_LINKER else INCB_NONE
            else -> INCB_NONE
        }
        previous = current
    }
    return count
}

private fun graphemeProperties(code: Int): Int {
    if (code in 32..126 || code in 0x4E00..0x9FFF) return GCB_OTHER
    // 韩文音节按是否包含尾音划分，省去近八百个交替区间。
    if (code in 0xAC00..0xD7A3) return if ((code - 0xAC00) % 28 == 0) GCB_LV else GCB_LVT
    // 表从 U+0000 开始，只存区间起点。二分查找不大于目标码点的最后一个起点。
    var low = 0
    var high = graphemeRanges.size
    while (low + 1 < high) {
        val mid = (low + high) ushr 1
        if (graphemeRanges[mid] ushr GRAPHEME_FLAG_BITS <= code) low = mid else high = mid
    }
    return graphemeRanges[low] and GRAPHEME_FLAG_MASK
}
