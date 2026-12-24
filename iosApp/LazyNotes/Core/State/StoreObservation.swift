import KotlinCoroutineSupport

extension KotlinTypedStateFlow {
    /// 在主线程持续收集共享状态流，随所属结构化任务（如 SwiftUI `.task`）取消自动退订，不关闭底层 Store。
    @MainActor
    func observe(_ receive: @MainActor (Element) -> Void) async {
        do {
            for try await value in asAsyncSequence() {
                guard !Task.isCancelled else { return }
                receive(value)
            }
        } catch is CancellationError {
            // 页面离开或任务重启时由结构化并发作用域自动取消。
        } catch {
            if !Task.isCancelled { assertionFailure("共享状态订阅异常：\(error)") }
        }
    }
}
