package com.lazynotes.android.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

/**
 * 跨页面复用的标签胶囊：外层保证 48dp 触控热区，支持多选复选框语义与移除按钮语义。
 *
 * @param label 胶囊内展示的文案（如 `#工作` 或 `#待整理 ×`）。
 * @param selected 是否处于选中态，控制强调背景与描边。
 * @param enabled 是否可交互；禁用时半透明且不可点击。
 * @param contentDescription 自定义无障碍描述；非空时替代内部文本朗读，避免读出“×”等符号。
 * @param onClickLabel 移除动作的读屏点击提示，仅在 [isRemovalAction] 为 true 时生效。
 * @param isRemovalAction 为 true 时按按钮语义处理，否则按复选框切换语义处理。
 * @param onClick 点击或切换选中态时的回调。
 */
@Composable
internal fun SelectableTagChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    contentDescription: String? = null,
    onClickLabel: String? = null,
    isRemovalAction: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val shape = RoundedCornerShape(7.dp)
    val bg = if (selected) colors.chipBackground else colors.background
    val fg = if (selected) colors.link else colors.ink
    val borderMod = if (selected) Modifier.border(1.dp, colors.link, shape) else Modifier
    // 外层保留 48dp 触控热区，内层通过同一交互源在圆角边框内绘制水波纹。
    val interactions = remember { MutableInteractionSource() }
    val interactionMod = if (isRemovalAction) {
        Modifier.clickable(
            interactionSource = interactions,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = Role.Button,
            onClick = onClick,
        )
    } else {
        Modifier.toggleable(
            interactionSource = interactions,
            indication = null,
            value = selected,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = { onClick() },
        )
    }
    val semanticsMod = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .then(semanticsMod)
            .then(interactionMod),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(shape)
                .background(bg)
                .then(borderMod)
                .indication(interactions, LocalIndication.current)
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            // 提供自定义无障碍描述时屏蔽视觉符号（如“×”），避免读屏播报重复或生硬。
            Text(
                text = label,
                color = fg,
                fontSize = 14.sp,
                modifier = if (contentDescription != null) Modifier.clearAndSetSemantics {} else Modifier,
            )
        }
    }
}

@Preview(name = "标签胶囊 · 浅色", showBackground = true)
@Preview(name = "标签胶囊 · 深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SelectableTagChipPreview() {
    LazyNotesTheme {
        Surface {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelectableTagChip(label = "#工作", selected = true, onClick = {})
                SelectableTagChip(label = "#灵感", selected = false, onClick = {})
                SelectableTagChip(
                    label = "#待整理 ×",
                    selected = true,
                    contentDescription = "移除待新建标签 待整理",
                    onClickLabel = "移除",
                    isRemovalAction = true,
                    onClick = {},
                )
            }
        }
    }
}
