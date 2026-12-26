import Foundation
import Observation
import LazyNotesShared

/// 仅输入栏观察正文，打字时无需刷新列表或跨语言传递字符串。
@MainActor
@Observable
final class TimelineDraft {
    var text: String
    /// 仅由共享层回填正文触发，普通输入不会重新唤起键盘；视图只能读取并通过回调回执清除。
    fileprivate(set) var editFocusRequested = false

    init(_ text: String = "") {
        self.text = text
    }
}

/// 首页时间线视图模型：通过 Kotlin 2.5 Swift Export 直接消费 `TimelineStore.state`。
/// 由视图 `.task` 驱动状态收集，页面销毁时关闭 Store，不持久化任何输入草稿。
@MainActor
@Observable
final class TimelineViewModel {
    let draft: TimelineDraft
    private let store: timeline.TimelineStore
    private let accountStore: account.AccountStore?

    /// 复用 Swift Export 转换出的数组，随 state 一起更新。
    private(set) var rows: [timeline.NoteRow]
    /// 共享层的页面快照，草稿输入独立更新。
    private(set) var state: timeline.TimelineState
    /// 当前账号状态快照，用于同步自定义昵称标题与顶栏头像。
    private(set) var accountState: account.AccountState?
    /// 当前正在编辑标签的笔记 ID，为 `nil` 时关闭标签编辑面板。
    private(set) var editingTagNoteId: String?

    init(accountStore: account.AccountStore? = nil) {
        let draft = TimelineDraft()
        self.draft = draft
        self.accountStore = accountStore
        // Store 在主线程同步载入或清空正文，后台暂停订阅时也不会漏掉写入结果。
        let created = timeline.IosTimeline.shared.create(account: accountStore?.state.value) { [weak draft] text in
            draft?.text = text
            draft?.editFocusRequested = !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
        }
        self.store = created
        let initial = created.state.value
        self.rows = initial.rows
        self.state = initial
        self.accountState = accountStore?.state.value
    }

    /// 析构时继承 MainActor 隔离，确保在主线程关闭 Store。
    isolated deinit {
        store.close()
    }

    /// 持续收集时间线状态流，随所属视图 `.task` 取消自动退订。
    func observe() async {
        await store.state.observe { next in
            // 共享层替换列表时才跨语言转换，其他状态更新复用已有行。
            if !next.sharesRowsWith(previous: state) {
                rows = next.rows
            }
            state = next
        }
    }

    /// 持续收集进程级账号状态流，同步首页自定义昵称标题与头像。
    func observeAccount() async {
        guard let accountStore else { return }
        await accountStore.state.observe { next in
            accountState = next
        }
    }

    /// 重试云端同步，不重复写入本地。
    func retrySync() { accountStore?.requestNoteSync() }
    /// 重试本地保存，不读取或覆盖输入区。
    func retrySave(id: String) { store.retrySave(id: id) }
    func submitNote() { store.submit(text: draft.text) }
    func requestEdit(id: String) { store.requestEdit(id: id, hasDraft: !draft.text.isEmpty) }
    func cancelEdit() { store.cancelEdit() }
    func deleteNote(id: String) { store.requestDelete(id: id) }
    func confirmDiscardDraft() { store.confirm() }
    func dismissDiscardConfirmation() { store.dismiss() }
    func retryRead() { store.retryRead() }
    func locateNote(id: String) { store.locateNote(id: id) }
    func acknowledgeScroll(id: String) { store.acknowledgeScroll(id: id) }
    /// 视图消费编辑回填聚焦请求后回执清除标记。
    func acknowledgeEditFocus() { draft.editFocusRequested = false }
    func refreshTime() { store.refreshTime() }

    /// 校验目标行仍存在且标签数据齐全后，更新 [editingTagNoteId] 驱动标签编辑面板展示。
    func openTagEditor(id: String) {
        if let latest = rows.first(where: { $0.id == id }), latest.canEditTags {
            editingTagNoteId = id
        }
    }

    /// 关闭标签编辑面板。
    func dismissTagEditor() {
        editingTagNoteId = nil
    }
}
