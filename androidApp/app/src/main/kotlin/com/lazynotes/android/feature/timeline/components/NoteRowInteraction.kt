package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/**
 * 笔记气泡交互包裹层：仅包裹可交互的笔记内容（头像和重试按钮位于长按区域外），
 * 负责外描边高亮动画、长按唤起与悬浮菜单定位。
 *
 * @param showHighlight 是否展示外描边高亮（正在编辑或检索定位命中）。
 * @param onEditOrRetry 菜单中“编辑”或“重试”回调；为空时隐藏写操作项。
 * @param onEditTags 菜单中“标签”回调；为空时隐藏标签入口。
 */
@Composable
internal fun NoteRowInteraction(
    row: NoteRow,
    showHighlight: Boolean,
    menuExpanded: Boolean,
    modifier: Modifier = Modifier,
    onDismissMenu: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onEditOrRetry: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null,
    onDelete: () -> Unit = {},
    onCopy: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalTimelineColors.current
    val highlightAlpha = animateFloatAsState(
        targetValue = if (showHighlight) 1f else 0f,
        animationSpec = tween(durationMillis = if (showHighlight) 180 else 420),
        label = "noteHighlight",
    )

    Box(modifier = modifier, contentAlignment = Alignment.TopEnd) {
        // 边框向气泡外绘制，动画只刷新绘制阶段，定位后行高和换行位置保持不变。
        val highlightModifier = Modifier.drawWithCache {
            val stroke = Stroke(width = 2.5.dp.toPx())
            val outset = 3.dp.toPx() - stroke.width / 2
            val origin = Offset(-outset, -outset)
            val bounds = Size(size.width + outset * 2, size.height + outset * 2)
            val radius = CornerRadius(9.dp.toPx() - stroke.width / 2)
            onDrawBehind {
                val alpha = highlightAlpha.value
                if (alpha > 0.01f) {
                    drawRoundRect(
                        colors.highlight.copy(alpha = alpha),
                        origin,
                        bounds,
                        radius,
                        style = stroke
                    )
                }
            }
        }
        Box(
            modifier = highlightModifier
                .combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { if (menuExpanded) onDismissMenu() },
                    onLongClick = if (row.canShowMenu) onLongClick else null,
                ),
            content = content,
        )
        if (menuExpanded && row.canShowMenu) {
            NoteBubbleMenu(
                onCopy = onCopy,
                failed = row.saveStatus == SaveStatus.Failed,
                onEditOrRetry = onEditOrRetry,
                onEditTags = onEditTags,
                onDelete = onDelete,
                onDismiss = onDismissMenu,
            )
        }
    }
}

@Preview(name = "编辑高亮 · 浅色", widthDp = 320)
@Preview(name = "编辑高亮 · 深色", widthDp = 320, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteRowInteractionPreview() {
    val row = TimelinePreviewFixtures.populated().rows.first()
    LazyNotesTheme {
        ComponentPreviewSurface {
            NoteRowInteraction(
                row = row,
                showHighlight = true,
                menuExpanded = false,
                modifier = Modifier.padding(8.dp),
                content = {
                    Text(
                        row.body,
                        modifier = Modifier.padding(12.dp),
                        color = LocalTimelineColors.current.ink
                    )
                },
            )
        }
    }
}
