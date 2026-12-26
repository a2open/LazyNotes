import LazyNotesShared

extension SkieSwiftFlowProtocol where AsyncIterator == SkieSwiftFlowIterator<Element> {
    /// 在主线程收集状态，页面任务取消时仅退订，Store 仍由持有它的模型负责关闭。
    @MainActor
    func observe(_ receive: @MainActor (Element) -> Void) async {
        for await value in self {
            guard !Task.isCancelled else { return }
            receive(value)
        }
    }
}
