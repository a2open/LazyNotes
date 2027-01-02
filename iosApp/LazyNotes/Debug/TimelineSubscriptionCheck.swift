#if DEBUG
import Combine
import LazyNotesShared

// Xcode 的启动参数加 -checkTimelineStore 即可验证 SKIE StateFlow，不写入笔记。
@MainActor
final class TimelineSubscriptionCheck {
    private var targets: [String] = []
    private var waiter: CheckedContinuation<Void, Never>?

    func run() async {
        await check("TS13", checkTimeline)
        await check("ST08", checkOrganization)
        await check("AT01", checkAuthExport)
    }

    // 订阅无首帧、一直处于加载态或取消后无法退出时，明确指出卡住的用例。
    private func check(_ name: String, _ action: @MainActor () async -> Void) async {
        let timeout = Task {
            try await Task.sleep(for: .seconds(10))
            preconditionFailure("\(name) 订阅自检超时")
        }
        defer { timeout.cancel() }
        await action()
        precondition(!Task.isCancelled, "\(name) 订阅自检被取消")
        print("\(name) SKIE OK")
    }

    // TS13：与页面共用 observe，验证取消、重新订阅和关闭 Store 各自的行为。
    private func checkTimeline() async {
        let store = IosTimeline.shared.create(accountStore: nil) { _ in }
        precondition(store.state.value.confirmation == nil)
        func subscribe() -> Task<Void, Never> {
            Task { [weak self] in
                await store.state.observe { state in
                    MainActor.preconditionIsolated()
                    guard let self, !state.loading else { return }
                    precondition(state.canWrite || state.confirmation != nil)
                    self.targets.append(state.confirmation?.id ?? "")
                    self.waiter?.resume()
                    self.waiter = nil
                }
                precondition(Task.isCancelled, "TS13 时间线订阅提前结束")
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
    }

    // 键入只刷新输入栏，不能发布页面变更或触发编辑回填聚焦。
    private func checkDraftIsolation() {
        let model = TimelineViewModel()
        var draftChanges = 0
        let draft = model.draft.objectWillChange.sink { draftChanges += 1 }
        let page = model.objectWillChange.sink { preconditionFailure("键入导致整页刷新") }
        withExtendedLifetime((draft, page)) {
            precondition(!model.draft.feedback(editing: false).showSubmit)
            model.draft.text = "草"
            precondition(model.draft.feedback(editing: false).canSubmit)
            model.draft.text = "草稿"
            precondition(draftChanges == 2 && model.draft.focusToken == 0)

            // 同一正文切换模式时必须更新反馈，读取反馈不应额外发布草稿。
            model.draft.text = "#工作"
            precondition(model.draft.feedback(editing: false).tagsOnly)
            precondition(model.draft.feedback(editing: true).canSubmit)
            precondition(model.draft.feedback(editing: false).tagsOnly)
            model.draft.text = ""
            precondition(!model.draft.feedback(editing: false).showSubmit)
            precondition(draftChanges == 4)

            // 回填编辑正文时请求聚焦，后续清空或仅有空白时不重复请求。
            model.draft.replaceDraft("编辑正文")
            precondition(model.draft.text == "编辑正文" && model.draft.focusToken == 1)
            model.draft.replaceDraft(" \n")
            model.draft.replaceDraft("")
            precondition(model.draft.text.isEmpty && model.draft.focusToken == 1)
            precondition(!model.draft.feedback(editing: false).showSubmit)
        }
    }

    // ST08：从 Swift 直接消费三个共享会话。只观察，不向真实数据库写入样例。
    private func checkOrganization() async {
        let lookup = IosSearch.shared.create(initialTagId: nil, accountStore: nil)
        let management = IosTags.shared.createManagement(accountStore: nil)
        let noteId = TimelinePreviewFixtures.shared.populated().rows.first!.id
        let editor = IosTags.shared.createEditor(noteId: noteId, accountStore: nil)
        defer {
            editor.close()
            management.close()
            lookup.close()
        }
        let tags = await management.state.requireSnapshot("ST08 标签管理") { !$0.loading }
        precondition(!tags.readFailed)
        let selection = await editor.state.requireSnapshot("ST08 标签编辑") { !$0.loading }
        precondition(!selection.readFailed)
        for keyword in ["", "恢复订阅"] {
            lookup.updateKeyword(keyword: keyword)
            let snapshot = await lookup.state.requireSnapshot("ST08 检索") { !$0.loading }
            precondition(!snapshot.readFailed && snapshot.keyword == keyword)
        }
    }

    // AT01：验证 SKIE 导出 AuthStore、AuthMode、AuthPreviewFixtures 与状态订阅，不发网络请求。
    private func checkAuthExport() async {
        // nil 是游客的有效首帧，不能被可空流误当成迭代结束。
        let guest = IosAccount.shared.create(environment: "")
        defer { guest.close() }
        precondition(guest.state.value == nil)
        let account = await guest.state.requireSnapshot("AT01 游客账号") { _ in true }
        precondition(account == nil)

        let auth = IosAccount.shared.createAuth(accountStore: nil, initialMode: .register)
        defer { auth.close() }
        precondition(auth.state.value.mode == .register)
        precondition(!auth.state.value.configured)
        auth.switchMode()
        let login = await auth.state.requireSnapshot("AT01 切换登录") { $0.mode == .login }
        precondition(!login.configured)
        let mergeSample = AuthPreviewFixtures.shared.guestMergeConfirm()
        precondition(mergeSample.noteCount == 20)
    }
}

private extension SkieSwiftFlowProtocol where AsyncIterator == SkieSwiftFlowIterator<Element> {
    /// 返回首个符合条件的快照。可空元素仍是有效的一帧，只有迭代提前结束才判定失败。
    @MainActor
    func requireSnapshot(_ name: String, matching matches: (Element) -> Bool) async -> Element {
        for await snapshot in self {
            MainActor.preconditionIsolated()
            if matches(snapshot) { return snapshot }
        }
        preconditionFailure("\(name) 未收到目标状态，订阅已结束")
    }
}
#endif
