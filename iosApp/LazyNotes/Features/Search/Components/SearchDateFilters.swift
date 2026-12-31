import LazyNotesShared
import SwiftUI

/// 日期预设和自定义区间。未通过校验的日期仅保留在本地草稿中。
struct SearchDateFilters: View {
    /// 当前已生效的日期筛选预设及自定义起止日期。
    let dates: SearchDates
    /// 自定义日期区间是否不完整或起始晚于结束，为 `true` 时显示错误提示。
    let invalidDates: Bool
    /// 外部重置版本号，每次递增时收起自定义日期区并清空本地草稿。
    let resetVersion: Int
    /// 日期筛选变更回调；非自定义预设时起止日期传 `nil`，自定义区间未选全时对应日期为 `nil`。
    let onUpdateDateFilter: (SearchPeriod, SearchDay?, SearchDay?) -> Void

    @Environment(\.timelineColors) private var palette
    @State private var customExpanded: Bool
    @State private var draftStart: SearchDay?
    @State private var draftEnd: SearchDay?
    @State private var activePicker: DatePickerTarget?

    init(
        dates: SearchDates,
        invalidDates: Bool,
        resetVersion: Int,
        onUpdateDateFilter: @escaping (SearchPeriod, SearchDay?, SearchDay?) -> Void
    ) {
        self.dates = dates
        self.invalidDates = invalidDates
        self.resetVersion = resetVersion
        self.onUpdateDateFilter = onUpdateDateFilter
        _customExpanded = State(initialValue: dates.period == .custom || invalidDates)
        _draftStart = State(initialValue: dates.start)
        _draftEnd = State(initialValue: dates.end)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    preset("全部日期", .all)
                    preset("今天", .today)
                    preset("近 7 天", .lastWeek)
                    preset("近 30 天", .lastMonth)
                    SearchFilterChip(
                        label: "自定义",
                        selected: customExpanded || dates.period == .custom
                    ) {
                        customExpanded = true
                        onUpdateDateFilter(.custom, draftStart, draftEnd)
                    }
                }
            }

            if customExpanded {
                customDateRangeView
            }
        }
        .onChange(of: resetVersion) { _ in
            customExpanded = false
            draftStart = nil
            draftEnd = nil
        }
        .sheet(item: $activePicker) { target in
            SearchDayPickerSheet(
                title: target == .start ? "选择开始日期" : "选择结束日期",
                initial: target == .start ? draftStart : draftEnd,
                onDismiss: { activePicker = nil },
                onConfirm: { selectedDay in
                    if target == .start {
                        draftStart = selectedDay
                    } else {
                        draftEnd = selectedDay
                    }
                    activePicker = nil
                    onUpdateDateFilter(.custom, draftStart, draftEnd)
                }
            )
            .presentationDetents([.medium, .large])
        }
    }

    private func preset(_ label: String, _ period: SearchPeriod) -> some View {
        SearchFilterChip(label: label, selected: !customExpanded && dates.period == period) {
            customExpanded = false
            onUpdateDateFilter(period, nil, nil)
        }
    }

    private var customDateRangeView: some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                dateButton(text: formatDay(draftStart) ?? "开始日期", hasValue: draftStart != nil) {
                    activePicker = .start
                }
                Text("至")
                    .font(.system(size: 14))
                    .foregroundStyle(palette.muted)
                dateButton(text: formatDay(draftEnd) ?? "结束日期", hasValue: draftEnd != nil) {
                    activePicker = .end
                }
            }
            if invalidDates {
                Text(draftStart == nil || draftEnd == nil ? "请选择完整的开始和结束日期" : "开始日期不能晚于结束日期")
                    .font(.system(size: 13))
                    .foregroundStyle(palette.danger)
            }
        }
    }

    private func dateButton(text: String, hasValue: Bool, action: @escaping () -> Void) -> some View
    {
        Button(action: action) {
            Text(text)
                .font(.system(size: 14))
                .foregroundStyle(hasValue ? palette.ink : palette.muted)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .fill(palette.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 8, style: .continuous)
                        .stroke(palette.divider, lineWidth: 0.5)
                )
        }
        .buttonStyle(.plain)
    }

    private func formatDay(_ day: SearchDay?) -> String? {
        guard let day else { return nil }
        return String(format: "%04d-%02d-%02d", day.year, day.month, day.day)
    }
}

private enum DatePickerTarget: String, Identifiable {
    case start
    case end
    var id: String { rawValue }
}

private struct SearchDayPickerSheet: View {
    let title: String
    let onDismiss: () -> Void
    let onConfirm: (SearchDay) -> Void

    @Environment(\.timelineColors) private var palette
    @State private var selectedDate: Date

    // SearchDay 按本地时区的公历年月日传输，不使用系统偏好的佛历或和历年份。
    private static var localGregorian: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .autoupdatingCurrent
        return calendar
    }

    init(
        title: String,
        initial: SearchDay?,
        onDismiss: @escaping () -> Void,
        onConfirm: @escaping (SearchDay) -> Void
    ) {
        self.title = title
        self.onDismiss = onDismiss
        self.onConfirm = onConfirm
        let initialDate: Date =
            if let initial {
                Self.localGregorian.date(
                    from: DateComponents(
                        year: Int(initial.year),
                        month: Int(initial.month),
                        day: Int(initial.day)
                    )
                ) ?? .now
            } else {
                .now
            }
        _selectedDate = State(initialValue: initialDate)
    }

    var body: some View {
        VStack(spacing: 0) {
            HStack {
                Button("取消", action: onDismiss)
                    .foregroundStyle(palette.muted)
                Spacer()
                Text(title)
                    .font(.system(size: 16, weight: .semibold))
                    .foregroundStyle(palette.ink)
                Spacer()
                Button("确定") {
                    let comps = Self.localGregorian.dateComponents(
                        [.year, .month, .day],
                        from: selectedDate
                    )
                    guard let year = comps.year, let month = comps.month, let dayOfMonth = comps.day
                    else { return }
                    let day = SearchDay(
                        year: Int32(year),
                        month: Int32(month),
                        day: Int32(dayOfMonth)
                    )
                    onConfirm(day)
                }
                .fontWeight(.medium)
                .foregroundStyle(palette.primary)
            }
            .padding(16)

            Rectangle().fill(palette.divider).frame(height: 0.5)

            DatePicker("", selection: $selectedDate, displayedComponents: .date)
                .datePickerStyle(.graphical)
                .labelsHidden()
                .tint(palette.primary)
                .padding(.horizontal, 12)

            Spacer(minLength: 0)
        }
        .background(palette.surface.ignoresSafeArea())
    }
}

#Preview("日期预设 · 浅色") {
    let state = SearchPreviewFixtures.shared.populated()
    SearchDateFilters(
        dates: state.dates,
        invalidDates: state.invalidDates,
        resetVersion: 0,
        onUpdateDateFilter: { _, _, _ in }
    )
    .preferredColorScheme(.light)
}

#Preview("日期无效 · 深色") {
    let state = SearchPreviewFixtures.shared.invalidDates()
    SearchDateFilters(
        dates: state.dates,
        invalidDates: state.invalidDates,
        resetVersion: 0,
        onUpdateDateFilter: { _, _, _ in }
    )
    .preferredColorScheme(.dark)
}
