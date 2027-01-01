package com.lazynotes.android.feature.timeline.components

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.lazynotes.android.feature.timeline.TimelineActions
import com.lazynotes.shared.timeline.NoteRow
import com.lazynotes.shared.timeline.SaveStatus
import com.lazynotes.shared.timeline.ScrollMode
import com.lazynotes.shared.timeline.ScrollRequest
import kotlinx.coroutines.flow.first

/**
 * 让最新笔记靠近输入栏，按稳定 ID 定位。
 *
 * @param rows 按创建时间升序传入，列表内部反向布局。
 * @param highlightedId 搜索定位的临时高亮，独立于编辑状态。
 * @param canWrite 控制菜单写操作和本地保存重试，不限制云端同步重试。
 * @param scrollRequest 仅传入可执行的请求，为 null 时保留当前位置。
 * @param onMenuChange 传笔记 ID 展开对应菜单，传 null 收起菜单。
 * @param avatarPath 气泡右侧展示的用户头像路径或 URL；为空时显示默认占位头像。
 */
@Composable
internal fun TimelineList(
    rows: List<NoteRow>,
    editingId: String?,
    highlightedId: String?,
    canWrite: Boolean,
    listState: LazyListState,
    scrollRequest: ScrollRequest?,
    menuRowId: String?,
    onMenuChange: (String?) -> Unit,
    actions: TimelineActions,
    avatarPath: String? = null,
) {
    // 共享层仍按时间正序提供数据。列表和定位共用倒序视图，最新笔记索引为 0。
    val newestFirst = remember(rows) { rows.asReversed() }
    TimelineScrollEffect(
        listState = listState,
        rows = newestFirst,
        scrollRequest = scrollRequest,
        onAcknowledgeScroll = actions.onAcknowledgeScroll,
    )

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        reverseLayout = true,
        verticalArrangement = Arrangement.Top,
        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 10.dp),
    ) {
        items(items = newestFirst, key = { it.id }) { row ->
            NoteRowItem(
                row = row,
                isEditing = row.id == editingId,
                isHighlighted = row.id == highlightedId,
                menuExpanded = menuRowId == row.id,
                onLongClick = { onMenuChange(row.id) },
                onDismissMenu = { onMenuChange(null) },
                onCopy = { actions.onCopyFullText(row.body) },
                onRetrySync = actions.onRetrySync,
                onEditOrRetry = if (!canWrite) null else ({
                    if (row.saveStatus == SaveStatus.Failed) actions.onRetrySave(row.id)
                    else actions.onRequestEdit(row.id)
                }),
                onEditTags = if (canWrite && row.canEditTags) ({ actions.onOpenTagEditor(row.id) }) else null,
                onDelete = { actions.onDeleteNote(row.id) },
                onTagClick = actions.onOpenTagSearch,
                avatarPath = avatarPath,
                onAvatarClick = actions.onOpenProfile,
            )
        }
    }
}

@Composable
private fun TimelineScrollEffect(
    listState: LazyListState,
    rows: List<NoteRow>,
    scrollRequest: ScrollRequest?,
    onAcknowledgeScroll: (String) -> Unit,
) {
    val request = scrollRequest ?: return
    val acknowledge = rememberUpdatedState(onAcknowledgeScroll)
    val contextOffsetPx = with(LocalDensity.current) { 72.dp.roundToPx() }
    LaunchedEffect(request, rows, listState, contextOffsetPx) {
        val index = rows.indexOfFirst { it.id == request.id }
        if (index < 0) return@LaunchedEffect

        // 反向布局默认将目标行底端对齐输入栏，首屏和发送可直接展示长笔记末尾。
        listState.scrollToItem(index)
        if (request.mode == ScrollMode.Locate) {
            // 偏移从底部起算。按实测行高将笔记开头移至上方，并留出少量上下文。
            val adjustment = snapshotFlow {
                val layout = listState.layoutInfo
                val item = layout.visibleItemsInfo.firstOrNull { it.key == request.id }
                    ?: return@snapshotFlow null
                val contentHeight = layout.viewportEndOffset - layout.afterContentPadding
                val context = minOf(contextOffsetPx, layout.viewportSize.height / 4)
                item.offset + item.size - (contentHeight - context)
            }.first { it != null } ?: return@LaunchedEffect
            if (adjustment != 0) listState.scrollBy(adjustment.toFloat())
        }
        acknowledge.value(request.id)
    }
}
