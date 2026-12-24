package com.lazynotes.android.feature.timeline

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.timeline.components.TimelineComposer
import com.lazynotes.android.feature.timeline.components.TimelineConfirmationDialog
import com.lazynotes.android.feature.timeline.components.TimelineContent
import com.lazynotes.android.ui.icon.MoreIcon
import com.lazynotes.android.ui.icon.SearchIcon
import com.lazynotes.android.ui.layout.ReadErrorBanner
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.timeline.TimelinePreviewFixtures
import com.lazynotes.shared.timeline.TimelineState

/**
 * 游客时间线首页纯 UI 组件：不持有 Store 或持久化状态，仅渲染 [state] 并转发回调。
 */
@Composable
internal fun TimelineScreen(
    input: TextFieldState,
    state: TimelineState,
    actions: TimelineActions,
    inputFocus: FocusRequester,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = LocalTimelineColors.current.background) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            TimelineTopBar(
                title = state.title,
                onOpenSearch = actions.onOpenSearch,
                onOpenChatInfo = actions.onOpenChatInfo,
            )
            if (state.showReadErrorBanner) {
                ReadErrorBanner(onRetry = actions.onRetryRead)
            }
            TimelineContent(
                state = state,
                actions = actions,
                modifier = Modifier.weight(1f),
            )
            TimelineComposer(
                isEditing = state.editingId != null,
                writing = state.writing,
                confirming = state.confirmation != null,
                canWrite = state.canWrite,
                input = input,
                inputFocus = inputFocus,
                onSubmit = actions.onSubmitNote,
                onCancelEdit = actions.onCancelEdit,
            )
        }
    }

    if (state.confirmation != null) {
        TimelineConfirmationDialog(
            onConfirm = actions.onConfirmDiscardDraft,
            onDismiss = actions.onDismissDiscardConfirmation,
        )
    }
}

@Composable
private fun TimelineTopBar(
    title: String,
    onOpenSearch: () -> Unit,
    onOpenChatInfo: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column(modifier = Modifier.fillMaxWidth().background(colors.bar).statusBarsPadding()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 6.dp),
        ) {
            Text(
                text = title,
                color = colors.ink,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center),
            )
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenSearch)
                        .semantics { contentDescription = "搜索" },
                    contentAlignment = Alignment.Center,
                ) {
                    SearchIcon(color = colors.ink)
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenChatInfo)
                        .semantics { contentDescription = "更多" },
                    contentAlignment = Alignment.Center,
                ) {
                    MoreIcon(color = colors.ink)
                }
            }
        }
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
    }
}

/** 仅用于 Compose Preview 渲染，复用共享层纯内存虚构状态，不打开真实数据库。 */
@Composable
private fun TimelineScreenPreviewHost(state: TimelineState, darkTheme: Boolean) {
    LazyNotesTheme(darkTheme = darkTheme) {
        val initial = state.rows.firstOrNull { it.id == state.editingId }?.body.orEmpty()
        TimelineScreen(
            input = rememberTextFieldState(initial),
            state = state,
            actions = TimelineActions(),
            inputFocus = remember { FocusRequester() },
        )
    }
}

@Preview(name = "空态 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TimelineEmptyLightPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.empty(), darkTheme = false)
}

@Preview(
    name = "空态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TimelineEmptyDarkPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.empty(), darkTheme = true)
}

@Preview(name = "时间线 · 小高度", showBackground = true, widthDp = 390, heightDp = 320)
@Preview(name = "时间线 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TimelinePopulatedLightPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.populated(), darkTheme = false)
}

@Preview(
    name = "时间线 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TimelinePopulatedDarkPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.populated(), darkTheme = true)
}

@Preview(name = "编辑态 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TimelineEditingLightPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.editing(), darkTheme = false)
}

@Preview(
    name = "编辑态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun TimelineEditingDarkPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.editing(), darkTheme = true)
}

@Preview(name = "读取失败 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun TimelineReadFailedPreview() {
    TimelineScreenPreviewHost(TimelinePreviewFixtures.readFailed(), darkTheme = false)
}
