import KotlinCoroutineSupport

/// 管理单个页面的 Swift Export 订阅。停订不关闭 Store，返回页面时可再次收集。
@MainActor
final class StoreObservation {
    private var task: Task<Void, Never>?

    /// 调用方弱捕获模型，防止订阅任务延长页面生命周期。
    func start<Value>(_ state: any KotlinTypedStateFlow<Value>, receive: @escaping @MainActor (Value) -> Void) {
        stop()
        task = Task {
            do {
                for try await value in state.asAsyncSequence() {
                    guard !Task.isCancelled else { return }
                    receive(value)
                }
            } catch is CancellationError {
                // 离开页面与重新订阅都会取消旧任务。
            } catch {
                if !Task.isCancelled { assertionFailure("共享状态订阅异常：\(error)") }
            }
        }
    }

    func stop() {
        task?.cancel()
        task = nil
    }

    deinit { task?.cancel() }
}
