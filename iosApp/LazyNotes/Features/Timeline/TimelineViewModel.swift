import Foundation
import Observation
import LazyNotesShared

/// 仅输入栏观察正文，打字时无需刷新列表或跨语言传递字符串。
@MainActor
@Observable
final class TimelineDraft {
    var text: String

    init(_ text: String = "") {
        self.text = text
    }
}

/// 首页时间线视图模型：通过 Kotlin 2.5 Swift Export 直接消费 `TimelineStore.state`。
/// 页面销毁时取消收集任务并关闭 Store，不持久化任何输入草稿。
@MainActor
@Observable
final class TimelineViewModel {
    let draft: TimelineDraft
    private let store: timeline.TimelineStore
    @ObservationIgnored private var observeTask: Task<Void, Never>?

    /// 复用 Swift Export 转换出的数组，随 state 一起更新。
    private(set) var rows: [timeline.NoteRow]
    /// 共享层的页面快照，草稿输入独立更新。
    private(set) var state: timeline.TimelineState

    init() {
        let draft = TimelineDraft()
        self.draft = draft
        // Store 在主线程同步载入或清空正文，后台暂停订阅时也不会漏掉写入结果。
        let created = timeline.IosTimeline.shared.create { [weak draft] text in
            draft?.text = text
        }
        self.store = created
        let initial = created.state.value
        self.rows = initial.rows
        self.state = initial
    }

    /// 析构时继承 MainActor 隔离，确保在主线程关闭 Store。
    isolated deinit {
        observeTask?.cancel()
        store.close()
    }

    /// 幂等启动状态流收集；重复进入前先取消旧任务，避免产生重复订阅。
    func startObserving() {
        observeTask?.cancel()
        // 弱捕获 self，避免异步任务延长页面模型生命周期。
        observeTask = Task { [weak self, store] in
            do {
                for try await next in store.state.asAsyncSequence() {
                    guard !Task.isCancelled, let self else { break }
                    // 写入、确认框等变化复用原列表，只在共享层替换列表时跨语言取行。
                    if !next.sharesRowsWith(previous: self.state) {
                        self.rows = next.rows
                    }
                    self.state = next
                }
            } catch is CancellationError {
                // 任务取消属于正常退订路径。
            } catch {
                assertionFailure("时间线状态流异常: \(error)")
            }
        }
    }

    /// 停止 UI 状态流收集；Store 本身保持存活，回到页面后可再次调用 [startObserving]。
    func stopObserving() {
        observeTask?.cancel()
        observeTask = nil
    }

    /// 重试指定气泡，不读取或覆盖输入区。
    func retrySave(id: String) { store.retrySave(id: id) }
    func submit() { store.submit(text: draft.text) }
    func requestEdit(id: String) { store.requestEdit(id: id, hasDraft: !draft.text.isEmpty) }
    func cancelEdit() { store.cancelEdit() }
    func requestDelete(id: String) { store.requestDelete(id: id) }
    func confirm() { store.confirm() }
    func dismiss() { store.dismiss() }
    func retryRead() { store.retryRead() }
    func acknowledgeScroll(sequence: Int64) { store.acknowledgeScroll(sequence: sequence) }
    func refreshTime() { store.refreshTime() }
}
