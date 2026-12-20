package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.timeline.ComponentPreviewSurface
import com.lazynotes.android.feature.timeline.LazyNotesTheme
import com.lazynotes.android.feature.timeline.LocalTimelineColors
import com.lazynotes.android.feature.timeline.TimelineActions
import com.lazynotes.shared.timeline.TimelineError
import com.lazynotes.shared.timeline.TimelineState

/** 保留列表位置，协调内容区的加载、重试、菜单和空白处点击。 */
@Composable
internal fun TimelineContent(
    state: TimelineState,
    actions: TimelineActions,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    var menuRowId by remember { mutableStateOf<String?>(null) }

    // 列表开始拖动时收起悬浮菜单，避免气泡移位后菜单悬空。
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            menuRowId = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .pointerInput(focusManager) {
                detectTapGestures(onTap = {
                    menuRowId = null
                    focusManager.clearFocus()
                })
            },
    ) {
        when {
            state.loading && state.rows.isEmpty() -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).size(28.dp),
                    color = colors.primary,
                    strokeWidth = 2.5.dp,
                )
            }
            state.error == TimelineError.ReadFailed && state.rows.isEmpty() -> {
                ReadErrorEmptyState(onRetry = actions.onRetryRead)
            }
            state.isEmpty -> {
                EmptyTimelineState()
            }
            else -> TimelineList(
                rows = state.rows,
                editingId = state.editingId,
                canWrite = state.canWrite,
                listState = listState,
                scrollTargetId = state.scrollTargetId,
                menuRowId = menuRowId,
                onMenuChange = { menuRowId = it },
                actions = actions,
            )
        }
    }
}

@Composable
private fun ReadErrorEmptyState(onRetry: () -> Unit) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = "加载失败，点击重试", color = colors.danger, fontSize = 15.sp)
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onRetry) {
            Text(text = "重试", color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun EmptyTimelineState() {
    val colors = LocalTimelineColors.current
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(44.dp)) {
            val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val bubble = Path().apply {
                moveTo(size.width * 0.22f, size.height * 0.2f)
                lineTo(size.width * 0.78f, size.height * 0.2f)
                quadraticTo(size.width * 0.9f, size.height * 0.2f, size.width * 0.9f, size.height * 0.34f)
                lineTo(size.width * 0.9f, size.height * 0.66f)
                quadraticTo(size.width * 0.9f, size.height * 0.8f, size.width * 0.78f, size.height * 0.8f)
                lineTo(size.width * 0.42f, size.height * 0.8f)
                lineTo(size.width * 0.22f, size.height * 0.92f)
                lineTo(size.width * 0.26f, size.height * 0.8f)
                lineTo(size.width * 0.22f, size.height * 0.8f)
                quadraticTo(size.width * 0.1f, size.height * 0.8f, size.width * 0.1f, size.height * 0.66f)
                lineTo(size.width * 0.1f, size.height * 0.34f)
                quadraticTo(size.width * 0.1f, size.height * 0.2f, size.width * 0.22f, size.height * 0.2f)
                close()
            }
            drawPath(bubble, color = colors.muted, style = stroke)
            drawLine(colors.muted, Offset(size.width * 0.3f, size.height * 0.44f), Offset(size.width * 0.7f, size.height * 0.44f), stroke.width, StrokeCap.Round)
            drawLine(colors.muted, Offset(size.width * 0.3f, size.height * 0.6f), Offset(size.width * 0.56f, size.height * 0.6f), stroke.width, StrokeCap.Round)
        }
        Spacer(Modifier.height(14.dp))
        Text(text = "记录此刻的想法", color = colors.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "像给自己发消息一样，随手记下生活。",
            color = colors.muted,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(name = "读取失败空态 · 浅色", showBackground = true, widthDp = 390, heightDp = 280)
@Preview(
    name = "读取失败空态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 280,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ReadErrorEmptyStatePreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            ReadErrorEmptyState(onRetry = {})
        }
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
            EmptyTimelineState()
        }
    }
}
