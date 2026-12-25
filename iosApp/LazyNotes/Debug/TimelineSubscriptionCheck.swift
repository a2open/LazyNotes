#if DEBUG
import LazyNotesShared

// Xcode 的启动参数加 -checkTimelineStore 即可验证 Swift Export StateFlow，不写入笔记。
@MainActor
final class TimelineSubscriptionCheck {
    private var targets: [String] = []
    private var waiter: CheckedContinuation<Void, Never>?

    func run() async {
        let store = timeline.IosTimeline.shared.create(account: nil) { _ in }
        precondition(store.state.value.confirmation == nil)
        // 弱引用避免异步订阅任务延长页面模型生命周期。
        func subscribe() -> Task<Void, Never> {
            Task { [weak self] in
                do {
                    for try await state in store.state.asAsyncSequence() {
                        MainActor.preconditionIsolated()
                        guard let self else { break }
                        guard !state.loading else { continue }
                        precondition(state.canWrite || state.confirmation != nil)
                        self.targets.append(state.confirmation?.id ?? "")
                        self.waiter?.resume()
                        self.waiter = nil
                    }
                } catch is CancellationError {
                    // 任务取消属于正常退订路径。
                } catch {
                    assertionFailure("Unexpected timeline state error: \(error)")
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
        print("TS13 Swift Export OK")
        await checkOrganization()
    }

    // ST08：从 Swift 直接消费三个共享会话。只观察，不向真实数据库写入样例。
    private func checkOrganization() async {
        let lookup = search.IosSearch.shared.create(initialTagId: nil, account: nil)
        let management = tags.IosTags.shared.createManagement(account: nil)
        let noteId = timeline.TimelinePreviewFixtures.shared.populated().rows.first!.id
        let editor = tags.IosTags.shared.createEditor(noteId: noteId, account: nil)
        defer {
            editor.close()
            management.close()
            lookup.close()
        }
        do {
            for try await snapshot in management.state.asAsyncSequence() where !snapshot.loading {
                precondition(!snapshot.readFailed)
                break
            }
            for try await snapshot in editor.state.asAsyncSequence() where !snapshot.loading {
                precondition(!snapshot.readFailed)
                break
            }
            for keyword in ["", "恢复订阅"] {
                lookup.updateKeyword(keyword: keyword)
                for try await snapshot in lookup.state.asAsyncSequence() where !snapshot.loading {
                    precondition(!snapshot.readFailed && snapshot.keyword == keyword)
                    break
                }
            }
            print("ST08 Swift Export OK")
            await checkAuthExport()
        } catch {
            assertionFailure("共享检索订阅失败：\(error)")
        }
    }

    // AT01：验证 Swift Export 导出 AuthStore、AuthMode、AuthPreviewFixtures 与状态订阅，不发网络请求。
    private func checkAuthExport() async {
        let auth = account.IosAccount.shared.createAuth(accountStore: nil, initialMode: .Register)
        defer { auth.close() }
        precondition(auth.state.value.mode == .Register)
        precondition(!auth.state.value.configured)
        auth.switchMode()
        do {
            for try await snapshot in auth.state.asAsyncSequence() where snapshot.mode == .Login {
                break
            }
            let mergeSample = account.AuthPreviewFixtures.shared.guestMergeConfirm()
            precondition(mergeSample.noteCount == 20)
            print("AT01 Swift Export OK")
        } catch {
            assertionFailure("共享认证订阅失败：\(error)")
        }
    }
}
#endif
