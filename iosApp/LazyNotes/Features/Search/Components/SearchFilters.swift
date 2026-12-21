import SwiftUI
import LazyNotesShared

/// 检索条件区：关键词输入、日期预设与自定义起止日选择器、未分类及多标签筛选。
struct SearchFilters: View {
    let state: search.SearchState
    let resetVersion: Int
    let onUpdateKeyword: (String) -> Void
    let onSetDates: (search.SearchPeriod, search.SearchDay?, search.SearchDay?) -> Void
    let onToggleTag: (String) -> Void
    let onToggleUntagged: () -> Void
    let onRetryRead: () -> Void

    @Environment(\.timelineColors) private var palette
    @State private var customExpanded: Bool
    @State private var draftStart: search.SearchDay?
    @State private var draftEnd: search.SearchDay?
    @State private var showAllTags = false
    @State private var activePicker: DatePickerTarget?

    init(
        state: search.SearchState,
        resetVersion: Int,
        onUpdateKeyword: @escaping (String) -> Void,
        onSetDates: @escaping (search.SearchPeriod, search.SearchDay?, search.SearchDay?) -> Void,
        onToggleTag: @escaping (String) -> Void,
        onToggleUntagged: @escaping () -> Void,
        onRetryRead: @escaping () -> Void
    ) {
        self.state = state
        self.resetVersion = resetVersion
        self.onUpdateKeyword = onUpdateKeyword
        self.onSetDates = onSetDates
        self.onToggleTag = onToggleTag
        self.onToggleUntagged = onToggleUntagged
        self.onRetryRead = onRetryRead
        _customExpanded = State(initialValue: state.dates.period == .Custom || state.invalidDates)
        _draftStart = State(initialValue: state.dates.start)
        _draftEnd = State(initialValue: state.dates.end)
    }

    var body: some View {
        let keywordBinding = Binding<String>(
            get: { state.keyword },
            set: { onUpdateKeyword($0) }
        )
        let activePeriod: search.SearchPeriod = customExpanded ? .Custom : state.dates.period

        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 8) {
                Image(systemName: "magnifyingglass")
                    .foregroundStyle(palette.muted)
                TextField("搜索笔记内容", text: keywordBinding)
                    .font(.system(size: 15))
                    .foregroundStyle(palette.ink)
                    .accessibilityLabel("搜索输入框")
                if !state.keyword.isEmpty {
                    Button { onUpdateKeyword("") } label: {
                        Image(systemName: "xmark.circle.fill")
                            .foregroundStyle(palette.muted)
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("清除关键词")
                }
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 10)
            .background(
                RoundedRectangle(cornerRadius: 8, style: .continuous)
                    .fill(palette.surface)
            )

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    periodChip("全部日期", selected: activePeriod == .All) {
                        customExpanded = false
                        onSetDates(.All, nil, nil)
                    }
                    periodChip("今天", selected: activePeriod == .Today) {
                        customExpanded = false
                        onSetDates(.Today, nil, nil)
                    }
                    periodChip("近 7 天", selected: activePeriod == .LastWeek) {
                        customExpanded = false
                        onSetDates(.LastWeek, nil, nil)
                    }
                    periodChip("近 30 天", selected: activePeriod == .LastMonth) {
                        customExpanded = false
                        onSetDates(.LastMonth, nil, nil)
                    }
                    periodChip("自定义", selected: activePeriod == .Custom) {
                        customExpanded = true
                        onSetDates(.Custom, draftStart, draftEnd)
                    }
                }
            }

            if customExpanded {
                customDateRangeView
            }

            if state.tagsFailed {
                Button(action: onRetryRead) {
                    HStack {
                        Text("标签加载失败，点击重试")
                            .font(.system(size: 13))
                            .foregroundStyle(palette.danger)
                        Spacer()
                        Text("重试")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundStyle(palette.primary)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .background(
                        RoundedRectangle(cornerRadius: 7, style: .continuous)
                            .fill(palette.surface)
                    )
                }
                .buttonStyle(.plain)
            }

            tagFilters
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .background(palette.background)
        .overlay(alignment: .bottom) {
            Rectangle().fill(palette.divider).frame(height: 0.5)
        }
        .onChange(of: resetVersion) { _, _ in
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
                    onSetDates(.Custom, draftStart, draftEnd)
                }
            )
            .presentationDetents([.medium, .large])
        }
    }

    // 快捷栏只占两行，完整列表支持长名称，选择直接回传共享状态。
    @ViewBuilder
    private var tagFilters: some View {
        let selected = Set(state.selectedIds)
        let items = state.availableTags
        HStack {
            periodChip("未分类", selected: state.untagged, action: onToggleUntagged)
            Spacer()
            if !items.isEmpty {
                Button("全部标签（已选 \(selected.count)）") { showAllTags = true }
                    .font(.system(size: 14))
                    .foregroundStyle(palette.link)
            }
        }
        .sheet(isPresented: $showAllTags) {
            NavigationStack {
                List {
                    periodChip("未分类", selected: state.untagged, action: onToggleUntagged)
                    ForEach(items, id: \.id) { tag in
                        periodChip("#\(tag.name)", selected: selected.contains(tag.id)) { onToggleTag(tag.id) }
                    }
                }
                .navigationTitle("全部标签（已选 \(selected.count)）")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .confirmationAction) {
                        Button("完成") { showAllTags = false }
                    }
                }
            }
            .presentationDetents([.medium, .large])
        }
        if !items.isEmpty {
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: 7) {
                    ForEach(items, id: \.id) { tag in
                        periodChip("#\(tag.name)", selected: selected.contains(tag.id)) { onToggleTag(tag.id) }
                            .lineLimit(1)
                            .frame(maxWidth: 234)
                    }
                }
            }
            .fixedSize(horizontal: false, vertical: true)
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
            if state.invalidDates {
                Text(draftStart == nil || draftEnd == nil ? "请选择完整的开始和结束日期" : "开始日期不能晚于结束日期")
                    .font(.system(size: 13))
                    .foregroundStyle(palette.danger)
            }
        }
    }

    private func dateButton(text: String, hasValue: Bool, action: @escaping () -> Void) -> some View {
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

    private func periodChip(_ label: String, selected: Bool, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(label)
                .font(.system(size: 14))
                .foregroundStyle(selected ? palette.link : palette.ink)
                .padding(.horizontal, 12)
                .padding(.vertical, 7)
                .background(
                    RoundedRectangle(cornerRadius: 7, style: .continuous)
                        .fill(selected ? palette.chipBackground : palette.surface)
                )
                .overlay(
                    RoundedRectangle(cornerRadius: 7, style: .continuous)
                        .stroke(selected ? palette.link : .clear, lineWidth: 1)
                )
        }
        .buttonStyle(.plain)
    }

    private func formatDay(_ day: search.SearchDay?) -> String? {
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
    let onConfirm: (search.SearchDay) -> Void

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
        initial: search.SearchDay?,
        onDismiss: @escaping () -> Void,
        onConfirm: @escaping (search.SearchDay) -> Void
    ) {
        self.title = title
        self.onDismiss = onDismiss
        self.onConfirm = onConfirm
        let initialDate: Date = if let initial {
            Self.localGregorian.date(
                from: DateComponents(year: Int(initial.year), month: Int(initial.month), day: Int(initial.day))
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
                    let comps = Self.localGregorian.dateComponents([.year, .month, .day], from: selectedDate)
                    guard let year = comps.year, let month = comps.month, let dayOfMonth = comps.day else { return }
                    let day = search.SearchDay(year: Int32(year), month: Int32(month), day: Int32(dayOfMonth))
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

#Preview("检索条件 · 浅色") {
    SearchFilters(
        state: search.SearchPreviewFixtures.shared.populated(),
        resetVersion: 0,
        onUpdateKeyword: { _ in },
        onSetDates: { _, _, _ in },
        onToggleTag: { _ in },
        onToggleUntagged: {},
        onRetryRead: {}
    )
    .preferredColorScheme(.light)
}

#Preview("自定义日期无效 · 深色") {
    SearchFilters(
        state: search.SearchPreviewFixtures.shared.invalidDates(),
        resetVersion: 0,
        onUpdateKeyword: { _ in },
        onSetDates: { _, _, _ in },
        onToggleTag: { _ in },
        onToggleUntagged: {},
        onRetryRead: {}
    )
    .preferredColorScheme(.dark)
}
