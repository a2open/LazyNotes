package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.format.NoteTimeFormatter
import com.lazynotes.android.ui.layout.ReadErrorBanner
import com.lazynotes.android.ui.layout.StateEmptyView
import com.lazynotes.android.ui.layout.StateLayout
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.ViewState
import com.lazynotes.shared.search.SearchPreviewFixtures
import com.lazynotes.shared.search.SearchResult
import com.lazynotes.shared.search.SearchState

private enum class SearchContentType { Count, Note }

/**
 * 组合检索结果区：区分加载、读错、零匹配与倒序结果列表。
 *
 * @param showReadErrorBanner 已有旧结果但本次刷新失败时是否展示顶部重试横幅。
 * @param canSelectResult 结果行是否可点击定位。
 * @param onSelectNote 点击某条检索结果时的回调，参数为笔记稳定 ID。
 */
@Composable
internal fun SearchResultList(
    results: List<SearchResult>,
    viewState: ViewState,
    showReadErrorBanner: Boolean,
    canSelectResult: Boolean,
    onSelectNote: (String) -> Unit,
    onResetFilters: () -> Unit,
    onRetryRead: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    val locale = LocalConfiguration.current.locales[0]
    val timeFormatter = remember(results, locale) { NoteTimeFormatter(locale = locale) }
    Column(modifier = modifier.fillMaxWidth()) {
        if (showReadErrorBanner) {
            ReadErrorBanner(onRetry = onRetryRead, message = "搜索失败，当前显示上次结果，点击重试")
        }

        StateLayout(
            state = viewState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onRetry = onRetryRead,
            empty = {
                StateEmptyView(
                    description = "没有找到相关笔记",
                    actionLabel = "清除条件",
                    onAction = onResetFilters,
                )
            },
        ) {
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item(key = "count", contentType = SearchContentType.Count) {
                    Text(
                        text = "${results.size} 条笔记",
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                }
                itemsIndexed(
                    items = results,
                    key = { _, item -> item.id },
                    contentType = { _, _ -> SearchContentType.Note },
                ) { index, item ->
                    SearchResultRow(
                        timeFormatter = timeFormatter,
                        result = item,
                        enabled = canSelectResult,
                        onClick = { onSelectNote(item.id) },
                    )
                    if (index < results.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 16.dp),
                            color = colors.divider,
                            thickness = 0.5.dp,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchResultRow(
    timeFormatter: NoteTimeFormatter,
    result: SearchResult,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = result.body,
            color = colors.ink,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = remember(result.createdAtMs, timeFormatter) {
                    timeFormatter.format(result.createdAtMs)
                },
                color = colors.muted,
                fontSize = 12.sp,
            )
            result.tags.forEach { tag ->
                Text(
                    text = "#${tag.name}",
                    color = colors.link,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Preview(name = "检索结果 · 浅色", showBackground = true, widthDp = 390, heightDp = 360)
@Preview(
    name = "检索结果 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 360,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchResultListPopulatedPreview() = ResultPreview(SearchPreviewFixtures.populated())

@Preview(name = "检索无结果 · 浅色", showBackground = true, widthDp = 390, heightDp = 260)
@Composable
private fun SearchResultListEmptyPreview() = ResultPreview(SearchPreviewFixtures.empty())

@Preview(
    name = "检索失败 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 260,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchResultListFailurePreview() = ResultPreview(SearchPreviewFixtures.readFailed())

@Preview(name = "静默刷新 · 浅色", showBackground = true, widthDp = 390, heightDp = 360)
@Composable
private fun SearchRefreshingPreview() = ResultPreview(SearchPreviewFixtures.refreshing())

@Preview(
    name = "刷新失败 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 360,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchRefreshFailedPreview() = ResultPreview(SearchPreviewFixtures.refreshFailed())

@Composable
private fun ResultPreview(preview: SearchState) {
    LazyNotesTheme {
        ComponentPreviewSurface {
            SearchResultList(
                results = preview.results,
                viewState = preview.viewState,
                showReadErrorBanner = preview.showReadErrorBanner,
                canSelectResult = preview.canSelectResult,
                onSelectNote = {},
                onResetFilters = {},
                onRetryRead = {},
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
