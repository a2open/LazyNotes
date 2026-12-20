package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.timeline.ComponentPreviewSurface
import com.lazynotes.android.feature.timeline.LazyNotesTheme
import com.lazynotes.android.feature.timeline.LocalTimelineColors
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.TimelinePreviewFixtures

/** 展示时间头、笔记气泡、编辑高亮与头像。 */
@Composable
internal fun NoteRowItem(
    row: NoteRow,
    isEditing: Boolean,
    menuExpanded: Boolean,
    onLongClick: () -> Unit,
    onDismissMenu: () -> Unit,
    onCopy: () -> Unit,
    onEditOrRetry: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        if (row.timeLabel != null) {
            Text(
                text = row.timeLabel!!,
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
            SaveIndicator(row.saveStatus, onEditOrRetry)
            // 锚定容器供长按悬浮菜单计算气泡屏幕坐标。
            Box(modifier = Modifier.weight(1f, fill = false), contentAlignment = Alignment.TopEnd) {
                val highlightModifier = if (isEditing) {
                    Modifier
                        .border(2.5.dp, colors.highlight, RoundedCornerShape(9.dp))
                        .padding(3.dp)
                } else Modifier
                Box(modifier = highlightModifier) {
                    // 右侧气泡小尖角，与气泡同色并略微向右伸出。
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 4.dp, y = 14.dp)
                            .size(10.dp),
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val arrow = Path().apply {
                                moveTo(0f, 0f)
                                lineTo(size.width, size.height / 2f)
                                lineTo(0f, size.height)
                                close()
                            }
                            drawPath(arrow, color = colors.bubble)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .widthIn(max = 290.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.bubble)
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { if (menuExpanded) onDismissMenu() },
                                onLongClick = if (row.canShowMenu) onLongClick else null,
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
                    }
                }
                if (menuExpanded && row.canShowMenu) {
                    NoteBubbleMenu(
                        onCopy = onCopy,
                        failed = row.saveStatus == SaveStatus.Failed,
                        onEditOrRetry = onEditOrRetry,
                        onDelete = onDelete,
                        onDismiss = onDismissMenu,
                    )
                }
            }
            Spacer(Modifier.size(11.dp))
            DefaultAvatar()
        }
    }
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

/** v0.1 统一默认方形圆角头像（无点击跳转）。 */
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

@Preview(name = "笔记气泡 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "笔记气泡 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun NoteRowItemPreview() {
    val row = TimelinePreviewFixtures.populated().rows.first()
    LazyNotesTheme {
        ComponentPreviewSurface {
            Box(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                NoteRowItem(
                    row = row,
                    isEditing = false,
                    menuExpanded = false,
                    onLongClick = {},
                    onDismissMenu = {},
                    onCopy = {},
                    onEditOrRetry = {},
                    onDelete = {},
                )
            }
        }
    }
}

@Preview(name = "笔记气泡编辑高亮 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "笔记气泡编辑高亮 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun NoteRowItemEditingPreview() {
    val row = TimelinePreviewFixtures.editing().rows.first()
    LazyNotesTheme {
        ComponentPreviewSurface {
            Box(Modifier.padding(horizontal = 13.dp, vertical = 10.dp)) {
                NoteRowItem(
                    row = row,
                    isEditing = true,
                    menuExpanded = false,
                    onLongClick = {},
                    onDismissMenu = {},
                    onCopy = {},
                    onEditOrRetry = {},
                    onDelete = {},
                )
            }
        }
    }
}

@Preview(name = "默认头像 · 浅色", showBackground = true)
@Preview(
    name = "默认头像 · 深色",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun DefaultAvatarPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Box(Modifier.padding(12.dp)) {
                DefaultAvatar()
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
                        menuExpanded = false,
                        onLongClick = {},
                        onDismissMenu = {},
                        onCopy = {},
                        onEditOrRetry = {},
                        onDelete = {},
                    )
                }
            }
        }
    }
}
