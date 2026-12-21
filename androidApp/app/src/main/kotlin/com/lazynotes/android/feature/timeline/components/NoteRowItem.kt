package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.NoteTag
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/** 单条气泡交互回调分组，避免组件参数过多。 */
internal class NoteRowCallbacks(
    val onLongClick: () -> Unit = {},
    val onDismissMenu: () -> Unit = {},
    val onCopy: () -> Unit = {},
    val onEditOrRetry: (() -> Unit)? = null,
    val onEditTags: (() -> Unit)? = null,
    val onDelete: () -> Unit = {},
    val onTagClick: (String) -> Unit = {},
)

/** 展示时间头、笔记气泡（正文与标签区分离）、编辑/定位高亮与头像。 */
@Composable
internal fun NoteRowItem(
    row: NoteRow,
    isEditing: Boolean,
    isHighlighted: Boolean,
    menuExpanded: Boolean,
    callbacks: NoteRowCallbacks,
) {
    val colors = LocalTimelineColors.current
    val highlightAlpha by animateFloatAsState(
        targetValue = if (isEditing || isHighlighted) 1f else 0f,
        animationSpec = tween(durationMillis = if (isEditing || isHighlighted) 180 else 420),
        label = "bubbleHighlight",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        row.timeLabel?.let { label ->
            Text(
                text = label,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 8.dp),
                color = colors.muted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.Top,
        ) {
            SaveIndicator(row.saveStatus, callbacks.onEditOrRetry)
            // 锚定容器供长按悬浮菜单计算气泡屏幕坐标。
            Box(modifier = Modifier.weight(1f, fill = false), contentAlignment = Alignment.TopEnd) {
                val highlightModifier = if (highlightAlpha > 0.01f) {
                    Modifier
                        .border(2.5.dp, colors.highlight.copy(alpha = highlightAlpha), RoundedCornerShape(9.dp))
                        .padding(3.dp)
                } else {
                    Modifier
                }
                Box(modifier = highlightModifier) {
                    BubbleTail(modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = 14.dp))
                    NoteBubbleBody(
                        row = row,
                        menuExpanded = menuExpanded,
                        callbacks = callbacks,
                    )
                }
                if (menuExpanded && row.canShowMenu) {
                    NoteBubbleMenu(
                        onCopy = callbacks.onCopy,
                        failed = row.saveStatus == SaveStatus.Failed,
                        onEditOrRetry = callbacks.onEditOrRetry,
                        onEditTags = callbacks.onEditTags,
                        onDelete = callbacks.onDelete,
                        onDismiss = callbacks.onDismissMenu,
                    )
                }
            }
            Spacer(Modifier.size(11.dp))
            DefaultAvatar()
        }
    }
}

@Composable
private fun BubbleTail(modifier: Modifier = Modifier) {
    val bubbleColor = LocalTimelineColors.current.bubble
    Box(modifier = modifier.size(10.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val arrow = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(0f, size.height)
                close()
            }
            drawPath(arrow, color = bubbleColor)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteBubbleBody(
    row: NoteRow,
    menuExpanded: Boolean,
    callbacks: NoteRowCallbacks,
) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = Modifier
            .widthIn(max = 290.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(colors.bubble)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { if (menuExpanded) callbacks.onDismissMenu() },
                onLongClick = if (row.canShowMenu) callbacks.onLongClick else null,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .semantics { contentDescription = "笔记气泡" },
    ) {
        Text(
            text = row.body,
            color = colors.bubbleInk,
            fontSize = 16.sp,
            lineHeight = 23.sp,
        )
        if (row.tags.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                row.tags.forEach { tag ->
                    BubbleTagChip(
                        tag = tag,
                        onClick = tag.id?.let { id -> { callbacks.onTagClick(id) } },
                    )
                }
            }
        }
    }
}

/** 气泡内的标签胶囊：仅已落库带 ID 的标签可点击跳转检索，与气泡长按手势分离。 */
@Composable
private fun BubbleTagChip(
    tag: NoteTag,
    onClick: (() -> Unit)?,
) {
    val colors = LocalTimelineColors.current
    val baseModifier = Modifier
        .clip(RoundedCornerShape(4.dp))
        .background(colors.bubbleTagBackground)
    val interactiveModifier = if (onClick != null) {
        baseModifier.clickable(onClick = onClick)
    } else {
        baseModifier
    }
    Text(
        text = "#${tag.name}",
        color = colors.bubbleTag,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 18.sp,
        modifier = interactiveModifier
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .semantics { contentDescription = "标签 ${tag.name}" },
    )
}

@Composable
private fun SaveIndicator(status: SaveStatus, onRetry: (() -> Unit)?) {
    val colors = LocalTimelineColors.current
    when (status) {
        SaveStatus.Failed -> IconButton(
            enabled = onRetry != null,
            onClick = { onRetry?.invoke() },
            modifier = Modifier.semantics { contentDescription = "保存失败，点击重试" },
        ) {
            Canvas(Modifier.size(21.dp)) { drawRetryArrow(colors.danger) }
        }
        SaveStatus.Saving -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                modifier = Modifier.size(17.dp).semantics { contentDescription = "保存中" },
                color = colors.muted,
                strokeWidth = 2.dp,
            )
        }
        SaveStatus.Pending, SaveStatus.Saved -> Unit
    }
}

/** 统一默认方形圆角头像（v0.2 仍无点击跳转）。 */
@Composable
private fun DefaultAvatar() {
    val colors = LocalTimelineColors.current
    Box(
        modifier = Modifier
            .size(39.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(colors.avatarBackground),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(26.dp)) {
            val ink = Color(0xFF4F3B1F)
            drawCircle(ink, radius = size.minDimension * 0.19f, center = Offset(size.width * 0.5f, size.height * 0.34f))
            val body = Path().apply {
                moveTo(size.width * 0.16f, size.height * 0.88f)
                quadraticTo(size.width * 0.16f, size.height * 0.58f, size.width * 0.5f, size.height * 0.58f)
                quadraticTo(size.width * 0.84f, size.height * 0.58f, size.width * 0.84f, size.height * 0.88f)
                close()
            }
            drawPath(body, color = ink)
        }
    }
}

@Preview(name = "带标签笔记气泡 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "带标签笔记气泡 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteRowItemPreview() {
    val rows = TimelinePreviewFixtures.populated().rows
    LazyNotesTheme {
        ComponentPreviewSurface {
            Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                rows.take(2).forEach { row ->
                    NoteRowItem(
                        row = row,
                        isEditing = false,
                        isHighlighted = false,
                        menuExpanded = false,
                        callbacks = NoteRowCallbacks(),
                    )
                }
            }
        }
    }
}

@Preview(name = "笔记气泡定位高亮 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "笔记气泡定位高亮 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteRowItemHighlightedPreview() {
    val row = TimelinePreviewFixtures.highlighted().rows[1]
    LazyNotesTheme {
        ComponentPreviewSurface {
            Box(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                NoteRowItem(
                    row = row,
                    isEditing = false,
                    isHighlighted = true,
                    menuExpanded = false,
                    callbacks = NoteRowCallbacks(),
                )
            }
        }
    }
}

@Preview(name = "保存失败与保存中 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "保存失败与保存中 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteSaveStatusPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Column(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                TimelinePreviewFixtures.savingAndFailed().rows.forEach { row ->
                    NoteRowItem(
                        row = row,
                        isEditing = false,
                        isHighlighted = false,
                        menuExpanded = false,
                        callbacks = NoteRowCallbacks(onEditOrRetry = {}),
                    )
                }
            }
        }
    }
}
