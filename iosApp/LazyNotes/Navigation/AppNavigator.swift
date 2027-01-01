import Combine
import Foundation

/// 带返回值类型的检查点。收发两端须共用同一个静态常量。
struct NavigationCheckpoint<Value>: Sendable {
    fileprivate let id = UUID()
}

/// 每个窗口独立管理一个导航栈。页面持有回调，导航器只暂存尚未交付的结果。
@MainActor
final class AppNavigator: ObservableObject {
    /// 系统返回手势和程序化跳转共用这份路径，根页面深度为 0。
    @Published var path: [AppDestination] = [] {
        didSet {
            // 被覆盖的页面仍可接收结果。只有出栈或被替换的页面才注销检查点。
            let retainedDepth = zip(oldValue, path).prefix { $0 == $1 }.count
            registrations.removeAll { $0.depth > retainedDepth }
        }
    }

    private struct Registration {
        let checkpointID: UUID
        let depth: Int
        var pendingValue: Any?
    }

    private var registrations: [Registration] = []

    /// 以检查点和栈深度区分接收页。首次激活时登记，返回时取走一次性结果。
    func activate<Value>(_ checkpoint: NavigationCheckpoint<Value>) -> Value? {
        if let index = registrations.lastIndex(where: {
            $0.checkpointID == checkpoint.id && $0.depth == path.count
        }) {
            // 先判断有无投递，避免将普通返回误读为显式传回的可选空值。
            guard let pending = registrations[index].pendingValue else { return nil }
            registrations[index].pendingValue = nil
            return pending as? Value
        }
        registrations.append(Registration(checkpointID: checkpoint.id, depth: path.count))
        return nil
    }

    /// 返回最近一层已登记该检查点的上游页面。找不到时保持原路径，不暂存结果。
    @discardableResult
    func returnToCheckpoint<Value>(
        _ checkpoint: NavigationCheckpoint<Value>,
        value: Value
    ) -> Bool {
        guard
            let index = registrations.lastIndex(where: {
                $0.checkpointID == checkpoint.id && $0.depth < path.count
            })
        else { return false }

        // 先投递再退栈，确保接收页重新显示时可以直接取走结果。
        let depth = registrations[index].depth
        registrations[index].pendingValue = value as Any
        path.removeLast(path.count - depth)
        return true
    }
}
