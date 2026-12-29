package com.lazynotes.shared.timeline

import com.lazynotes.shared.tags.NoteInputStatus
import com.lazynotes.shared.tags.TagInputRules
import org.cpf.kotlin.akinterop.annotation.KNExportClass
import org.cpf.kotlin.akinterop.annotation.KNExportFunction

/** 仅保留可见反馈，正文变化但反馈相同时，输入栏可复用显示状态。 */
@KNExportClass(exportAll = true)
@ConsistentCopyVisibility
data class ComposerFeedback internal constructor(
    /** 编辑时始终显示保存，新建时根据输入内容决定是否显示发送。 */
    val showSubmit: Boolean,
    /** 仅表示内容有效，页面仍需检查写入权限。 */
    val canSubmit: Boolean,
    /** 纯标签输入需提示补充正文。 */
    val tagsOnly: Boolean,
    /** 字数、标签计数或纠错提示，无需展示时为空。 */
    val counter: String?,
    /** 需要突出提示时为真，达到标签上限但未超出时使用普通颜色。 */
    val warning: Boolean,
)

/** 按时间线输入模式同步校验一次。编辑时井号保留在正文，提交时 Store 仍会独立校验。 */
@KNExportFunction
fun composerFeedback(text: String, editing: Boolean): ComposerFeedback {
    val status = TagInputRules.validate(text, editing)
    return with(status) {
        ComposerFeedback(
            showSubmit = editing || hasBody || tagCount > 0 || hasInvisibleBody,
            canSubmit = canSubmit,
            tagsOnly = tagCount > 0 && !hasBody && !hasInvisibleBody && !hasInvalidTag,
            counter = counterText(),
            warning = hasInvalidTag || hasInvisibleBody || excess > 0 || tooManyTags,
        )
    }
}

private fun NoteInputStatus.counterText(): String? {
    if (hasInvalidTag) return "标签含不可见字符，请重新输入标签"
    if (hasInvisibleBody) return "正文只有空白或不可见字符，请补充正文"
    // 标签数量小于上限时不展示，达到或超过上限时才提示。
    val showTagCount = tagCount >= tagLimit
    if (excess == 0 && !showTagCount) return null
    return buildString {
        if (excess > 0) {
            append("${bodyCount}/${bodyLimit} 字，超出 ${excess} 字")
        }
        if (showTagCount) {
            if (isNotEmpty()) append(" · ")
            append("标签 ${tagCount}/${tagLimit}")
        }
        if (tooManyTags) append("，请移除多余标签")
    }
}
