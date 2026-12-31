package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.component.UserAvatar
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.NoteTag
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/**
 * 时间线单条笔记行：展示时间头、左侧保存/同步状态指示器、笔记气泡（正文与标签区分离）、编辑/定位高亮与右侧头像。
 *
 * @param isHighlighted 该条笔记是否因检索定位命中而处于临时高亮态。
 * @param onEditOrRetry 编辑或重试本地保存失败笔记回调；为空时隐藏写操作项并禁用重试按钮。
 * @param onEditTags 打开单条笔记标签编辑面板回调；为空时隐藏菜单标签入口。
 * @param onTagClick 点击气泡内已落库标签胶囊回调，参数为标签 ID。
 * @param avatarPath 右侧用户头像路径或 URL；为空时显示默认占位头像。
 * @param onAvatarClick 点击右侧用户头像（无障碍描述“个人主页”）回调。
 */
@Composable
internal fun NoteRowItem(
    row: NoteRow,
    isEditing: Boolean,
    isHighlighted: Boolean,
    menuExpanded: Boolean,
    onLongClick: () -> Unit = {},
    onDismissMenu: () -> Unit = {},
    onCopy: () -> Unit = {},
    onRetrySync: () -> Unit = {},
    onEditOrRetry: (() -> Unit)? = null,
    onEditTags: (() -> Unit)? = null,
    onDelete: () -> Unit = {},
    onTagClick: (String) -> Unit = {},
    avatarPath: String? = null,
    onAvatarClick: () -> Unit = {},
) {
    val colors = LocalTimelineColors.current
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
            RowStatusIndicator(
                status = row.saveStatus,
                syncFailed = row.syncFailed,
                onRetrySave = onEditOrRetry,
                onRetrySync = onRetrySync,
            )
            NoteRowInteraction(
                row = row,
                showHighlight = isEditing || isHighlighted,
                menuExpanded = menuExpanded,
                modifier = Modifier.weight(1f, fill = false),
                onDismissMenu = onDismissMenu,
                onLongClick = onLongClick,
                onEditOrRetry = onEditOrRetry,
                onEditTags = onEditTags,
                onDelete = onDelete,
                onCopy = onCopy,
                {
                    BubbleTail(
                        modifier = Modifier.align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = 14.dp)
                    )
                    NoteBubbleBody(row, onTagClick)
                },
            )
            Spacer(Modifier.size(11.dp))
            UserAvatar(
                avatarPath = avatarPath,
                contentDescription = "个人主页",
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onAvatarClick),
            )
        }
    }
}

@Composable
private fun BubbleTail(modifier: Modifier = Modifier) {
    val bubbleColor = LocalTimelineColors.current.bubble
    Spacer(
        modifier.size(10.dp).drawWithCache {
            val arrow = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, size.height / 2f)
                lineTo(0f, size.height)
                close()
            }
            onDrawBehind { drawPath(arrow, color = bubbleColor) }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoteBubbleBody(
    row: NoteRow,
    onTagClick: (String) -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = Modifier
            .widthIn(max = 290.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(colors.bubble)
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
                        onClick = tag.id?.let { id -> { onTagClick(id) } },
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
private fun RowStatusIndicator(
    status: SaveStatus,
    syncFailed: Boolean,
    onRetrySave: (() -> Unit)?,
    onRetrySync: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    if (syncFailed) {
        IconButton(
            onClick = onRetrySync,
            modifier = Modifier.semantics { contentDescription = "同步失败，点击重试" },
        ) {
            Canvas(Modifier.size(21.dp)) {
                drawCircle(colors.danger)
                drawLine(
                    Color.White,
                    center.copy(y = size.height * .22f),
                    center.copy(y = size.height * .58f),
                    2.dp.toPx()
                )
                drawCircle(Color.White, 1.2.dp.toPx(), center.copy(y = size.height * .74f))
            }
        }
        return
    }
    when (status) {
        SaveStatus.Failed -> IconButton(
            enabled = onRetrySave != null,
            onClick = { onRetrySave?.invoke() },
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

@Preview(name = "带标签笔记气泡 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "带标签笔记气泡 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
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
                    )
                }
            }
        }
    }
}

@Preview(name = "笔记气泡定位高亮 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "笔记气泡定位高亮 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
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
                )
            }
        }
    }
}

@Preview(name = "保存与同步状态 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "保存与同步状态 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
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
                        onEditOrRetry = {},
                    )
                }
            }
        }
    }
}
