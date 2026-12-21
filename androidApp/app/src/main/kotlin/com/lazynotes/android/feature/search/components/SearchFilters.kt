package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.android.ui.component.SelectableTagChip
import com.lazynotes.android.ui.icon.SearchIcon
import com.lazynotes.shared.search.SearchDay
import com.lazynotes.shared.search.SearchPeriod
import com.lazynotes.shared.search.SearchPreviewFixtures
import com.lazynotes.shared.search.SearchState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** 检索条件区：关键词输入、日期预设与自定义起止日、未分类及多标签筛选。 */
@Composable
internal fun SearchFilters(
    state: SearchState,
    resetVersion: Int,
    onUpdateKeyword: (String) -> Unit,
    onSetDates: (SearchPeriod, SearchDay?, SearchDay?) -> Unit,
    onToggleTag: (String) -> Unit,
    onToggleUntagged: () -> Unit,
    onRetryRead: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    var customExpanded by remember { mutableStateOf(state.dates.period == SearchPeriod.Custom || state.invalidDates) }
    var draftStart by remember { mutableStateOf(state.dates.start) }
    var draftEnd by remember { mutableStateOf(state.dates.end) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    // 外部点击「重置」或「清除条件」时收起自定义日期并清空草稿起止日。
    LaunchedEffect(resetVersion) {
        if (resetVersion > 0) {
            customExpanded = false
            draftStart = null
            draftEnd = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = state.keyword,
            onValueChange = onUpdateKeyword,
            singleLine = true,
            leadingIcon = { SearchIcon(color = colors.muted) },
            trailingIcon = if (state.keyword.isNotEmpty()) {
                {
                    TextButton(onClick = { onUpdateKeyword("") }) {
                        Text("清除", color = colors.muted, fontSize = 13.sp)
                    }
                }
            } else {
                null
            },
            placeholder = { Text("搜索笔记内容", color = colors.muted, fontSize = 15.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = colors.ink,
                unfocusedTextColor = colors.ink,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.divider,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
            ),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "搜索输入框" },
        )

        val activePeriod = if (customExpanded) SearchPeriod.Custom else state.dates.period
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DatePeriodOption(SearchPeriod.All, "全部日期", activePeriod == SearchPeriod.All) {
                customExpanded = false
                onSetDates(SearchPeriod.All, null, null)
            }
            DatePeriodOption(SearchPeriod.Today, "今天", activePeriod == SearchPeriod.Today) {
                customExpanded = false
                onSetDates(SearchPeriod.Today, null, null)
            }
            DatePeriodOption(SearchPeriod.LastWeek, "近 7 天", activePeriod == SearchPeriod.LastWeek) {
                customExpanded = false
                onSetDates(SearchPeriod.LastWeek, null, null)
            }
            DatePeriodOption(SearchPeriod.LastMonth, "近 30 天", activePeriod == SearchPeriod.LastMonth) {
                customExpanded = false
                onSetDates(SearchPeriod.LastMonth, null, null)
            }
            DatePeriodOption(SearchPeriod.Custom, "自定义", activePeriod == SearchPeriod.Custom) {
                customExpanded = true
                onSetDates(SearchPeriod.Custom, draftStart, draftEnd)
            }
        }

        if (customExpanded) {
            CustomDateRangeRow(
                start = draftStart,
                end = draftEnd,
                invalidDates = state.invalidDates,
                onPickStart = { pickingStart = true },
                onPickEnd = { pickingStart = false },
            )
        }

        if (state.tagsFailed) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(7.dp))
                    .background(colors.surface)
                    .clickable(onClick = onRetryRead)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("标签加载失败，点击重试", color = colors.danger, fontSize = 13.sp)
                Text("重试", color = colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        TagFilters(state, onToggleTag, onToggleUntagged)
    }
    HorizontalDivider(color = colors.divider, thickness = 0.5.dp)

    pickingStart?.let { isStart ->
        SearchDayPickerDialog(
            initial = if (isStart) draftStart else draftEnd,
            onDismiss = { pickingStart = null },
            onSelect = { day ->
                if (isStart) {
                    draftStart = day
                } else {
                    draftEnd = day
                }
                pickingStart = null
                onSetDates(SearchPeriod.Custom, draftStart, draftEnd)
            },
        )
    }
}

/** 只占用两行，超长名称在完整列表中展示；面板与快捷栏共用 Store 的实时选择。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagFilters(state: SearchState, onToggleTag: (String) -> Unit, onToggleUntagged: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selected = remember(state.selectedIds) { state.selectedIds.toSet() }
    val colors = LocalTimelineColors.current
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        FilterChipItem("未分类", state.untagged, onToggleUntagged)
        if (state.availableTags.isNotEmpty()) {
            TextButton(onClick = { expanded = true }) {
                Text("全部标签（已选 ${selected.size}）", color = colors.link)
            }
        }
    }
    if (state.availableTags.isNotEmpty()) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            items(state.availableTags, key = { it.id }) { tag ->
                FilterChipItem("#${tag.name}", tag.id in selected) { onToggleTag(tag.id) }
            }
        }
    }
    if (expanded) {
        ModalBottomSheet(onDismissRequest = { expanded = false }, containerColor = colors.surface) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text("全部标签（已选 ${selected.size}）", color = colors.ink)
                TextButton(onClick = { expanded = false }) { Text("完成", color = colors.link) }
            }
            LazyColumn(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                item { SelectableTagChip("未分类", state.untagged, onClick = onToggleUntagged) }
                items(state.availableTags, key = { it.id }) { tag ->
                    SelectableTagChip("#${tag.name}", tag.id in selected) { onToggleTag(tag.id) }
                }
            }
        }
    }
}

@Composable
private fun DatePeriodOption(
    period: SearchPeriod,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChipItem(label = label, selected = selected, onClick = onClick)
}

@Composable
private fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    val bg = if (selected) colors.chipBackground else colors.surface
    val fg = if (selected) colors.link else colors.ink
    val borderMod = if (selected) Modifier.border(1.dp, colors.link, RoundedCornerShape(7.dp)) else Modifier
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(text = label, color = fg, fontSize = 14.sp, modifier = Modifier.widthIn(max = 210.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CustomDateRangeRow(
    start: SearchDay?,
    end: SearchDay?,
    invalidDates: Boolean,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DateButton(
                text = start?.formatIso() ?: "开始日期",
                hasValue = start != null,
                onClick = onPickStart,
                modifier = Modifier.weight(1f),
            )
            Text("至", color = colors.muted, fontSize = 14.sp)
            DateButton(
                text = end?.formatIso() ?: "结束日期",
                hasValue = end != null,
                onClick = onPickEnd,
                modifier = Modifier.weight(1f),
            )
        }
        if (invalidDates) {
            val hint = if (start == null || end == null) {
                "请选择完整的开始和结束日期"
            } else {
                "开始日期不能晚于结束日期"
            }
            Text(text = hint, color = colors.danger, fontSize = 13.sp)
        }
    }
}

@Composable
private fun DateButton(
    text: String,
    hasValue: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.surface)
            .border(0.5.dp, colors.divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (hasValue) colors.ink else colors.muted,
            fontSize = 14.sp,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDayPickerDialog(
    initial: SearchDay?,
    onDismiss: () -> Unit,
    onSelect: (SearchDay) -> Unit,
) {
    val colors = LocalTimelineColors.current
    val initialMillis = initial?.toUtcMillis() ?: LocalDate.now().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = pickerState.selectedDateMillis ?: return@TextButton
                    val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    onSelect(SearchDay(date.year, date.monthValue, date.dayOfMonth))
                },
            ) {
                Text("确定", color = colors.primary, fontWeight = FontWeight.Medium)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = colors.muted)
            }
        },
    ) {
        DatePicker(state = pickerState)
    }
}

private fun SearchDay.formatIso(): String = "%04d-%02d-%02d".format(year, month, day)

private fun SearchDay.toUtcMillis(): Long =
    LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Preview(name = "检索条件 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "检索条件 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchFiltersPreview() {
    LazyNotesTheme {
        Column {
            SearchFilters(
                state = SearchPreviewFixtures.populated(),
                resetVersion = 0,
                onUpdateKeyword = {},
                onSetDates = { _, _, _ -> },
                onToggleTag = {},
                onToggleUntagged = {},
                onRetryRead = {},
            )
        }
    }
}

@Preview(name = "自定义日期无效 · 浅色", showBackground = true, widthDp = 390)
@Preview(name = "自定义日期无效 · 深色", showBackground = true, widthDp = 390, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchFiltersInvalidDatesPreview() {
    LazyNotesTheme {
        Column {
            SearchFilters(
                state = SearchPreviewFixtures.invalidDates(),
                resetVersion = 0,
                onUpdateKeyword = {},
                onSetDates = { _, _, _ -> },
                onToggleTag = {},
                onToggleUntagged = {},
                onRetryRead = {},
            )
        }
    }
}
