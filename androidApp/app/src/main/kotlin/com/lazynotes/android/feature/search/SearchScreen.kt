package com.lazynotes.android.feature.search

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.search.components.SearchDateFilters
import com.lazynotes.android.feature.search.components.SearchKeywordField
import com.lazynotes.android.feature.search.components.SearchResultList
import com.lazynotes.android.feature.search.components.SearchTagFilters
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.android.ui.format.NoteTimeFormatter
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.search.SearchDay
import com.lazynotes.shared.search.SearchPeriod
import com.lazynotes.shared.search.SearchPreviewFixtures
import com.lazynotes.shared.search.SearchState

/** 组合检索页事件分组，由路由一次绑定，预览使用无副作用的默认操作。 */
internal class SearchActions(
    /** 返回上一级页面。 */
    val onBack: () -> Unit = {},
    /** 更新搜索关键词输入。 */
    val onUpdateKeyword: (String) -> Unit = {},
    /** 更新日期预设或自定义起止日期筛选条件。 */
    val onUpdateDateFilter: (SearchPeriod, SearchDay?, SearchDay?) -> Unit = { _, _, _ -> },
    /** 切换指定 ID 标签的筛选选中态。 */
    val onToggleTag: (String) -> Unit = {},
    /** 切换“未分类”筛选条件。 */
    val onToggleUntagged: () -> Unit = {},
    /** 清空全部关键词、日期与标签筛选条件。 */
    val onResetFilters: () -> Unit = {},
    /** 读取或检索失败后重新加载。 */
    val onRetryRead: () -> Unit = {},
    /** 选中某条检索结果笔记并回传其稳定 ID。 */
    val onSelectNote: (String) -> Unit = {},
)

/** 组合检索纯展示页面：消费 [SearchState]，将条件变更与结果定位事件转发给路由。 */
@Composable
internal fun SearchScreen(
    timeFormatter: NoteTimeFormatter,
    state: SearchState,
    actions: SearchActions = SearchActions(),
) {
    val colors = LocalTimelineColors.current
    val focusManager = LocalFocusManager.current
    var resetVersion by remember { mutableIntStateOf(0) }

    val handleReset: () -> Unit = {
        focusManager.clearFocus()
        resetVersion++
        actions.onResetFilters()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        // 子控件优先处理点击，输入框和清除按钮不触发空白区收键盘。
        Column(
            modifier = Modifier.fillMaxSize().pointerInput(focusManager) {
                detectTapGestures(onTap = { focusManager.clearFocus() })
            },
        ) {
            PageTopBar(title = "查看聊天记录", onBack = actions.onBack) {
                TextButton(onClick = handleReset) {
                    Text(
                        text = "重置",
                        color = colors.link,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 2.dp),
                    )
                }
            }
            // 横屏或键盘展开时，筛选区可独立滚动，保留结果区。
            BoxWithConstraints(Modifier.weight(1f).navigationBarsPadding().imePadding()) {
                val filterLimit = maxHeight * 0.6f
                Column(Modifier.fillMaxSize()) {
                    SearchFilterPanel(Modifier.heightIn(max = filterLimit)) {
                        SearchKeywordField(state.keyword, actions.onUpdateKeyword)
                        SearchDateFilters(
                            state.dates,
                            state.invalidDates,
                            resetVersion,
                            actions.onUpdateDateFilter
                        )
                        SearchTagFilters(
                            availableTags = state.availableTags,
                            selectedIds = state.selectedIds,
                            untagged = state.untagged,
                            tagsFailed = state.tagsFailed,
                            onToggleTag = actions.onToggleTag,
                            onToggleUntagged = actions.onToggleUntagged,
                            onRetryRead = actions.onRetryRead,
                        )
                    }
                    SearchResultList(
                        timeFormatter = timeFormatter,
                        results = state.results,
                        viewState = state.viewState,
                        showReadErrorBanner = state.showReadErrorBanner,
                        canSelectResult = state.canSelectResult,
                        onSelectNote = actions.onSelectNote,
                        onResetFilters = handleReset,
                        onRetryRead = actions.onRetryRead,
                        modifier = Modifier.weight(1f).dismissKeyboardOnScroll(),
                    )
                }
            }
        }
    }
}

/** 仅响应用户纵向拖动，不消耗结果列表的滚动距离。 */
@Composable
private fun Modifier.dismissKeyboardOnScroll(): Modifier {
    val focusManager = LocalFocusManager.current
    val connection = remember(focusManager) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f) focusManager.clearFocus()
                return Offset.Zero
            }
        }
    }
    return nestedScroll(connection)
}

@Composable
private fun SearchFilterPanel(modifier: Modifier, content: @Composable () -> Unit) {
    val colors = LocalTimelineColors.current
    Column(modifier.verticalScroll(rememberScrollState())) {
        Column(
            modifier = Modifier.fillMaxWidth().background(colors.background)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            content()
        }
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
    }
}

@Composable
private fun SearchScreenPreviewHost(state: SearchState, darkTheme: Boolean) {
    LazyNotesTheme(darkTheme = darkTheme) {
        SearchScreen(state = state, timeFormatter = remember { NoteTimeFormatter() })
    }
}

@Preview(name = "检索结果 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchPopulatedLightPreview() =
    SearchScreenPreviewHost(SearchPreviewFixtures.populated(), darkTheme = false)

@Preview(
    name = "检索结果 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchPopulatedDarkPreview() =
    SearchScreenPreviewHost(SearchPreviewFixtures.populated(), darkTheme = true)

@Preview(name = "检索无结果 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchEmptyPreview() =
    SearchScreenPreviewHost(SearchPreviewFixtures.empty(), darkTheme = false)

@Preview(
    name = "检索未分类 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 844,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchUntaggedPreview() =
    SearchScreenPreviewHost(SearchPreviewFixtures.untagged(), darkTheme = true)

@Preview(name = "检索日期无效 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchInvalidDatesPreview() =
    SearchScreenPreviewHost(SearchPreviewFixtures.invalidDates(), darkTheme = false)

@Preview(name = "检索读取失败 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchReadFailedPreview() =
    SearchScreenPreviewHost(SearchPreviewFixtures.readFailed(), darkTheme = false)
