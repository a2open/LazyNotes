package com.lazynotes.android.feature.search.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.search.SearchDates
import com.lazynotes.shared.search.SearchDay
import com.lazynotes.shared.search.SearchPeriod
import com.lazynotes.shared.search.SearchPreviewFixtures
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 组合检索日期筛选区：仅向外提交日期选择，未完成的范围草稿与日期选择弹窗由本组件持有。
 *
 * @param dates 当前生效的日期预设及自定义起止日。
 * @param invalidDates 自定义起止日期是否不完整或起止倒挂，为 true 时展示校验提示。
 * @param resetVersion 外部重置版本号，递增时收起自定义日期区并清空草稿起止日。
 * @param onUpdateDateFilter 切换日期预设或确认自定义起止日时的回调；非自定义预设时起止日均为 null。
 */
@Composable
internal fun SearchDateFilters(
    dates: SearchDates,
    invalidDates: Boolean,
    resetVersion: Int,
    onUpdateDateFilter: (SearchPeriod, SearchDay?, SearchDay?) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    var customExpanded by remember { mutableStateOf(dates.period == SearchPeriod.Custom || invalidDates) }
    var draftStart by remember { mutableStateOf(dates.start) }
    var draftEnd by remember { mutableStateOf(dates.end) }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }

    // 外部点击「重置」或「清除条件」时收起自定义日期并清空草稿起止日。
    LaunchedEffect(resetVersion) {
        if (resetVersion > 0) {
            customExpanded = false
            draftStart = null
            draftEnd = null
            pickingStart = null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val activePeriod = if (customExpanded) SearchPeriod.Custom else dates.period
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchPeriod.entries.forEach { period ->
                SearchFilterChip(period.label(), activePeriod == period) {
                    focusManager.clearFocus()
                    customExpanded = period == SearchPeriod.Custom
                    if (customExpanded) onUpdateDateFilter(period, draftStart, draftEnd)
                    else onUpdateDateFilter(period, null, null)
                }
            }
        }

        if (customExpanded) {
            CustomDateRangeRow(
                start = draftStart,
                end = draftEnd,
                invalidDates = invalidDates,
                onPickStart = {
                    focusManager.clearFocus()
                    pickingStart = true
                },
                onPickEnd = {
                    focusManager.clearFocus()
                    pickingStart = false
                },
            )
        }
    }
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
                onUpdateDateFilter(SearchPeriod.Custom, draftStart, draftEnd)
            },
        )
    }
}

private fun SearchPeriod.label(): String = when (this) {
    SearchPeriod.All -> "全部日期"
    SearchPeriod.Today -> "今天"
    SearchPeriod.LastWeek -> "近 7 天"
    SearchPeriod.LastMonth -> "近 30 天"
    SearchPeriod.Custom -> "自定义"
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
    val initialMillis = initial?.toUtcMillis() ?: LocalDate.now()
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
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
        SearchDayPickerContent(pickerState)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchDayPickerContent(state: DatePickerState) {
    DatePicker(state = state)
}

private fun SearchDay.formatIso(): String = "%04d-%02d-%02d".format(year, month, day)

private fun SearchDay.toUtcMillis(): Long =
    LocalDate.of(year, month, day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

@Preview(name = "日期与无效范围 · 浅色", showBackground = true, widthDp = 390)
@Preview(
    name = "日期与无效范围 · 深色",
    showBackground = true,
    widthDp = 390,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun SearchDateFiltersPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val invalid = SearchPreviewFixtures.invalidDates()
                SearchDateFilters(SearchPreviewFixtures.populated().dates, false, 0) { _, _, _ -> }
                SearchDateFilters(invalid.dates, true, 0) { _, _, _ -> }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Preview(name = "选择日期 · 浅色", widthDp = 360)
@Preview(name = "选择日期 · 深色", widthDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SearchDayPickerPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            SearchDayPickerContent(
                rememberDatePickerState(
                    initialSelectedDateMillis = SearchDay(
                        2026,
                        12,
                        21
                    ).toUtcMillis()
                )
            )
        }
    }
}
