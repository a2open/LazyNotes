import Foundation

@main
enum NoteTimeFormatterTests {
    static func main() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(secondsFromGMT: 0)!
        let parser = ISO8601DateFormatter()
        let note = parser.date(from: "2025-12-31T18:05:00Z")!
        let timestamp = Int64(note.timeIntervalSince1970 * 1000)

        func check(_ now: String, _ expected: String) {
            let actual = NoteTimeFormatter.format(
                createdAtMs: timestamp,
                now: parser.date(from: now)!,
                calendar: calendar
            )
            precondition(actual == expected, "预期 \(expected)，实际为 \(actual)")
        }

        // 同一时刻在 UTC 已经跨年，在东八区笔记仍属于今天。
        check("2026-01-01T00:00:00Z", "昨天 18:05")
        check("2026-01-02T00:00:00Z", "2025年12月31日 18:05")
        calendar.timeZone = TimeZone(secondsFromGMT: 8 * 3600)!
        check("2026-01-01T00:00:00Z", "02:05")
        check("2026-01-03T00:00:00Z", "1月1日 02:05")
        print("NoteTimeFormatterTests OK")
    }
}
