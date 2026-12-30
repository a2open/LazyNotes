import Foundation

/// 按与时间线一致的本地日历规则格式化笔记创建时间。
enum NoteTimeFormatter {
    /// 格式化笔记创建时间。
    /// - Parameters:
    ///   - createdAtMs: 笔记创建时间戳（Unix 毫秒）。
    ///   - now: 用于判定今天/昨天的当前时间。
    ///   - calendar: 本地日历与时区配置。
    static func format(
        createdAtMs: Int64,
        now: Date = .now,
        calendar: Calendar = .current
    ) -> String {
        let date = Date(timeIntervalSince1970: TimeInterval(createdAtMs) / 1000.0)
        let components = calendar.dateComponents([.year, .month, .day, .hour, .minute], from: date)
        let nowYear = calendar.component(.year, from: now)
        let hour = components.hour ?? 0
        let minute = components.minute ?? 0
        let time = String(format: "%02d:%02d", hour, minute)

        if calendar.isDate(date, inSameDayAs: now) {
            return time
        }
        if let yesterday = calendar.date(byAdding: .day, value: -1, to: now),
            calendar.isDate(date, inSameDayAs: yesterday)
        {
            return "昨天 \(time)"
        }
        let month = components.month ?? 1
        let day = components.day ?? 1
        let year = components.year ?? nowYear
        if year == nowYear {
            return "\(month)月\(day)日 \(time)"
        }
        return "\(year)年\(month)月\(day)日 \(time)"
    }
}
