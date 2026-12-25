import Foundation
import Network

/// 监听系统网络连通性：从断开恢复为可用时在主执行器回调触发同步，任务取消时自动注销。
enum NetworkSyncMonitor {
    static func observeRecovery(onRecover: @escaping @MainActor () -> Void) async {
        let monitor = NWPathMonitor()
        let queue = DispatchQueue(label: "com.lazynotes.network-monitor")
        var hadUnavailable = false
        let stream = AsyncStream<Bool> { continuation in
            monitor.pathUpdateHandler = { path in
                continuation.yield(path.status == .satisfied)
            }
            continuation.onTermination = { _ in
                monitor.cancel()
            }
            monitor.start(queue: queue)
        }
        for await satisfied in stream {
            if !satisfied {
                hadUnavailable = true
            } else if hadUnavailable {
                hadUnavailable = false
                await onRecover()
            }
        }
    }
}
