package com.lazynotes.android.feature.search

import android.content.res.Configuration
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.feature.search.components.SearchFilters
import com.lazynotes.android.feature.search.components.SearchResultList
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.component.PageTopBar
import com.lazynotes.shared.search.SearchDay
import com.lazynotes.shared.search.SearchPeriod
import com.lazynotes.shared.search.SearchPreviewFixtures
import com.lazynotes.shared.search.SearchState

/** 组合检索页事件分组，由路由一次绑定，预览使用无副作用的默认操作。 */
internal class SearchActions(
    val onBack: () -> Unit = {},
    val onUpdateKeyword: (String) -> Unit = {},
    val onSetDates: (SearchPeriod, SearchDay?, SearchDay?) -> Unit = { _, _, _ -> },
    val onToggleTag: (String) -> Unit = {},
    val onToggleUntagged: () -> Unit = {},
    val onReset: () -> Unit = {},
    val onRetryRead: () -> Unit = {},
    val onSelectNote: (String) -> Unit = {},
)

/** 组合检索纯展示页面：消费 [SearchState]，将条件变更与结果定位事件转发给路由。 */
@Composable
internal fun SearchScreen(
    state: SearchState,
    actions: SearchActions,
) {
    val colors = LocalTimelineColors.current
    var resetVersion by remember { mutableIntStateOf(0) }

    fun handleReset() {
        resetVersion++
        actions.onReset()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            PageTopBar(title = "查看聊天记录", onBack = actions.onBack) {
                TextButton(onClick = ::handleReset) {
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
                    Column(Modifier.heightIn(max = filterLimit).verticalScroll(rememberScrollState())) {
                        SearchFilters(
                            state = state,
                            resetVersion = resetVersion,
                            onUpdateKeyword = actions.onUpdateKeyword,
                            onSetDates = actions.onSetDates,
                            onToggleTag = actions.onToggleTag,
                            onToggleUntagged = actions.onToggleUntagged,
                            onRetryRead = actions.onRetryRead,
                        )
                    }
                    SearchResultList(
                        state = state,
                        onSelectNote = actions.onSelectNote,
                        onReset = ::handleReset,
                        onRetryRead = actions.onRetryRead,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchScreenPreviewHost(state: SearchState, darkTheme: Boolean) {
    LazyNotesTheme(darkTheme = darkTheme) {
        SearchScreen(
            state = state,
            actions = SearchActions(),
        )
    }
}

@Preview(name = "检索结果 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchPopulatedLightPreview() = SearchScreenPreviewHost(SearchPreviewFixtures.populated(), darkTheme = false)

@Preview(name = "检索结果 · 深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchPopulatedDarkPreview() = SearchScreenPreviewHost(SearchPreviewFixtures.populated(), darkTheme = true)

@Preview(name = "检索无结果 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchEmptyPreview() = SearchScreenPreviewHost(SearchPreviewFixtures.empty(), darkTheme = false)

@Preview(name = "检索未分类 · 深色", showBackground = true, widthDp = 390, heightDp = 844, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchUntaggedPreview() = SearchScreenPreviewHost(SearchPreviewFixtures.untagged(), darkTheme = true)

@Preview(name = "检索日期无效 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchInvalidDatesPreview() = SearchScreenPreviewHost(SearchPreviewFixtures.invalidDates(), darkTheme = false)

@Preview(name = "检索读取失败 · 浅色", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SearchReadFailedPreview() = SearchScreenPreviewHost(SearchPreviewFixtures.readFailed(), darkTheme = false)
