package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lazynotes.android.feature.timeline.TimelineActions
import com.lazynotes.android.ui.layout.StateEmptyView
import com.lazynotes.android.ui.layout.StateLayout
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.ViewState
import com.lazynotes.shared.timeline.TimelineState
import kotlinx.coroutines.flow.first

/**
 * 首页时间线主内容区：保留列表滚动位置，统一协调加载/失败/空态切换、悬浮菜单自动收起与空白区轻点收键盘。
 *
 * @param avatarPath 气泡右侧展示的用户头像路径或 URL；为空时显示默认占位头像。
 */
@Composable
internal fun TimelineContent(
    state: TimelineState,
    actions: TimelineActions,
    modifier: Modifier = Modifier,
    avatarPath: String? = null,
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var menuRowId by remember { mutableStateOf<String?>(null) }

    // 列表开始拖动时收起悬浮菜单，避免气泡移位后菜单悬空。
    if (menuRowId != null) {
        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress }.first { it }
            menuRowId = null
        }
    }

    StateLayout(
        state = state.viewState,
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(focusManager) {
                detectTapGestures(
                    onTap = {
                        menuRowId = null
                        focusManager.clearFocus()
                    }
                )
            },
        onRetry = actions.onRetryRead,
        empty = { EmptyTimelineState() },
    ) {
        TimelineList(
            rows = state.rows,
            editingId = state.editingId,
            highlightedId = state.highlightedId,
            canWrite = state.canWrite,
            listState = listState,
            // 由共享层在加载中或读取失败时暂缓暴露 Locate 请求，恢复后再执行定位。
            scrollRequest = state.readyScrollRequest,
            menuRowId = menuRowId,
            onMenuChange = { menuRowId = it },
            avatarPath = avatarPath,
            actions = actions,
        )
    }
}

@Composable
private fun EmptyTimelineState() {
    StateEmptyView(
        title = "记录此刻的想法",
        description = "像给自己发消息一样，随手记下生活。",
        icon = { EmptyTimelineBubbleIcon() },
    )
}

@Composable
private fun EmptyTimelineBubbleIcon() {
    val colors = LocalTimelineColors.current
    Canvas(Modifier.size(44.dp)) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val bubble = Path().apply {
            moveTo(size.width * 0.22f, size.height * 0.2f)
            lineTo(size.width * 0.78f, size.height * 0.2f)
            quadraticTo(
                size.width * 0.9f,
                size.height * 0.2f,
                size.width * 0.9f,
                size.height * 0.34f
            )
            lineTo(size.width * 0.9f, size.height * 0.66f)
            quadraticTo(
                size.width * 0.9f,
                size.height * 0.8f,
                size.width * 0.78f,
                size.height * 0.8f
            )
            lineTo(size.width * 0.42f, size.height * 0.8f)
            lineTo(size.width * 0.22f, size.height * 0.92f)
            lineTo(size.width * 0.26f, size.height * 0.8f)
            lineTo(size.width * 0.22f, size.height * 0.8f)
            quadraticTo(
                size.width * 0.1f,
                size.height * 0.8f,
                size.width * 0.1f,
                size.height * 0.66f
            )
            lineTo(size.width * 0.1f, size.height * 0.34f)
            quadraticTo(
                size.width * 0.1f,
                size.height * 0.2f,
                size.width * 0.22f,
                size.height * 0.2f
            )
            close()
        }
        drawPath(bubble, color = colors.muted, style = stroke)
        drawLine(
            colors.muted,
            Offset(size.width * 0.3f, size.height * 0.44f),
            Offset(size.width * 0.7f, size.height * 0.44f),
            stroke.width,
            StrokeCap.Round
        )
        drawLine(
            colors.muted,
            Offset(size.width * 0.3f, size.height * 0.6f),
            Offset(size.width * 0.56f, size.height * 0.6f),
            stroke.width,
            StrokeCap.Round
        )
    }
}

@Preview(name = "空态 · 浅色", showBackground = true, widthDp = 390, heightDp = 320)
@Preview(
    name = "空态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 320,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun EmptyTimelineStatePreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            StateLayout(
                state = ViewState.Empty,
                modifier = Modifier.fillMaxSize(),
                empty = { EmptyTimelineState() },
            ) {}
        }
    }
}
