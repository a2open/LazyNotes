#if DEBUG
import Combine
import LazyNotesShared

// Xcode 的启动参数加 -checkTimelineStore 即可验证 SKIE StateFlow，不写入笔记。
@MainActor
final class TimelineSubscriptionCheck {
    private var targets: [String] = []
    private var waiter: CheckedContinuation<Void, Never>?

    func run() async {
        let store = IosTimeline.shared.create(account: nil) { _ in }
        precondition(store.state.value.confirmation == nil)
        // 弱引用避免异步订阅任务延长页面模型生命周期。
        func subscribe() -> Task<Void, Never> {
            Task { [weak self] in
                for await state in store.state {
                    MainActor.preconditionIsolated()
                    guard let self else { break }
                    guard !state.loading else { continue }
                    precondition(state.canWrite || state.confirmation != nil)
                    self.targets.append(state.confirmation?.id ?? "")
                    self.waiter?.resume()
                    self.waiter = nil
                }
            }
        }
        func waitForCount(_ count: Int) async {
            if targets.count >= count { return }
            await withCheckedContinuation { continuation in
                waiter = continuation
            }
        }
        let first = subscribe()
        await waitForCount(1)
        precondition(targets == [""])
        first.cancel()
        first.cancel()
        await first.value
        // 仅触发放弃草稿确认，不写入数据库。
        store.requestEdit(id: "test-id", hasDraft: true)
        precondition(store.state.value.confirmation?.id == "test-id")
        precondition(targets.count == 1)
        let second = subscribe()
        await waitForCount(2)
        precondition(targets == ["", "test-id"])
        store.close()
        store.dismiss()
        await Task.yield()
        precondition(store.state.value.confirmation?.id == "test-id")
        precondition(targets.count == 2)
        // StateFlow 不会随 Store.close() 结束，调用方需显式取消收集任务。
        second.cancel()
        await second.value
        checkDraftIsolation()
        print("TS13 SKIE OK")
        await checkOrganization()
    }

    // 键入只刷新输入栏，不能发布页面变更或触发编辑回填聚焦。
    private func checkDraftIsolation() {
        let model = TimelineViewModel()
        var draftChanges = 0
        let draft = model.draft.objectWillChange.sink { draftChanges += 1 }
        let page = model.objectWillChange.sink { preconditionFailure("键入导致整页刷新") }
        withExtendedLifetime((draft, page)) {
            model.draft.text = "草"
            model.draft.text = "草稿"
            precondition(draftChanges == 2 && !model.draft.editFocusRequested)
        }
    }

    // ST08：从 Swift 直接消费三个共享会话。只观察，不向真实数据库写入样例。
    private func checkOrganization() async {
        let lookup = IosSearch.shared.create(initialTagId: nil, account: nil)
        let management = IosTags.shared.createManagement(account: nil)
        let noteId = TimelinePreviewFixtures.shared.populated().rows.first!.id
        let editor = IosTags.shared.createEditor(noteId: noteId, account: nil)
        defer {
            editor.close()
            management.close()
            lookup.close()
        }
        for await snapshot in management.state where !snapshot.loading {
            precondition(!snapshot.readFailed)
            break
        }
        for await snapshot in editor.state where !snapshot.loading {
            precondition(!snapshot.readFailed)
            break
        }
        for keyword in ["", "恢复订阅"] {
            lookup.updateKeyword(keyword: keyword)
            for await snapshot in lookup.state where !snapshot.loading {
                precondition(!snapshot.readFailed && snapshot.keyword == keyword)
                break
            }
        }
        print("ST08 SKIE OK")
        await checkAuthExport()
    }

    // AT01：验证 SKIE 导出 AuthStore、AuthMode、AuthPreviewFixtures 与状态订阅，不发网络请求。
    private func checkAuthExport() async {
        // nil 是游客的有效首帧，不能被可空流误当成迭代结束。
        let guest = IosAccount.shared.create(environment: "")
        defer { guest.close() }
        precondition(guest.state.value == nil)
        var receivedGuest = false
        for await account in guest.state {
            MainActor.preconditionIsolated()
            precondition(account == nil)
            receivedGuest = true
            break
        }
        precondition(receivedGuest)

        let auth = IosAccount.shared.createAuth(accountStore: nil, initialMode: .register)
        defer { auth.close() }
        precondition(auth.state.value.mode == .register)
        precondition(!auth.state.value.configured)
        auth.switchMode()
        for await snapshot in auth.state where snapshot.mode == .login {
            break
        }
        let mergeSample = AuthPreviewFixtures.shared.guestMergeConfirm()
        precondition(mergeSample.noteCount == 20)
        print("AT01 SKIE OK")
    }
}
#endif
