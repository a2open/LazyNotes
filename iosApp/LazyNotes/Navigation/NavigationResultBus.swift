import SwiftUI

/// 窗口级一次性页面回传总线。
/// 以普通引用类型持有，读写结果不会触发根导航视图重建；
/// 按「结果类型 + 通道」隔离，避免多个调用方共用同一页面时串台。
@MainActor
final class NavigationResultBus {
    private struct Slot: Hashable {
        let type: ObjectIdentifier
        let channel: String
    }

    private var values: [Slot: Any] = [:]

    /// 投递一次性结果；同一类型与通道下会覆盖尚未消费的旧值。
    /// - Parameters:
    ///   - result: 待回传的结果值。
    ///   - channel: 目标通道标识，默认 `"default"`；通用页面返回给多个调用方时需传入调用方专属标识。
    func send<Result>(_ result: Result, channel: String = "default") {
        values[Slot(type: ObjectIdentifier(Result.self), channel: channel)] = result
    }

    /// 读取并立即清空结果，避免普通返回或重新显示时重复触发。
    /// - Parameters:
    ///   - type: 期望消费的结果类型。
    ///   - channel: 与投递端一致的通道标识，默认 `"default"`。
    /// - Returns: 尚未消费的结果；不存在或类型不匹配时返回 `nil`。
    func consume<Result>(_ type: Result.Type, channel: String = "default") -> Result? {
        let slot = Slot(type: ObjectIdentifier(type), channel: channel)
        defer { values.removeValue(forKey: slot) }
        return values[slot] as? Result
    }
}

extension EnvironmentValues {
    /// 当前窗口的页面回传总线；设为可选值以避免缺失注入时静默写入临时实例。
    @Entry var navigationResultBus: NavigationResultBus?
}
