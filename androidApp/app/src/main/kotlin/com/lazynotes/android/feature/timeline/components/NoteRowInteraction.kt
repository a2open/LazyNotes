package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/** 仅包裹可交互的笔记内容，头像和重试按钮位于长按区域外。 */
@Composable
internal fun NoteRowInteraction(
    row: NoteRow,
    showHighlight: Boolean,
    menuExpanded: Boolean,
    onLongClick: () -> Unit = {},
    onDismissMenu: () -> Unit = {},
    onCopy: () -> Unit = {},
    onEditOrRetry: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null,
    onDelete: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalTimelineColors.current
    val highlightAlpha by animateFloatAsState(
        targetValue = if (showHighlight) 1f else 0f,
        animationSpec = tween(durationMillis = if (showHighlight) 180 else 420),
        label = "noteHighlight",
    )

    Box(modifier = modifier, contentAlignment = Alignment.TopEnd) {
        val highlightModifier = if (highlightAlpha > 0.01f) {
            Modifier
                .border(2.5.dp, colors.highlight.copy(alpha = highlightAlpha), RoundedCornerShape(9.dp))
                .padding(3.dp)
        } else {
            Modifier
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
            NoteRowInteraction(row, showHighlight = true, menuExpanded = false) {
                Text(row.body, modifier = Modifier.padding(12.dp), color = LocalTimelineColors.current.ink)
            }
        }
    }
}
