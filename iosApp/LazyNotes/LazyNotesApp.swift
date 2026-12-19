import SwiftUI
import LazyNotesShared

// @main 是 iOS 应用入口。WindowGroup 为每个窗口构建根视图。
@main
struct LazyNotesApp: App {
    #if DEBUG
    init() {
        if ProcessInfo.processInfo.arguments.contains("-checkTimelineStore") {
            Task {
                await TimelineSubscriptionCheck().run()
            }
        }
    }
    #endif

    var body: some Scene {
        WindowGroup {
            // Swift Export 将 Kotlin object 暴露为 .shared 单例，快照由共享模块创建。
            TimelineSample(snapshot: TimelinePreview.shared.snapshot())
        }
    }
}

// 和 Compose 一样，用不可变输入描述界面。联调样例不持有可变业务状态。
struct TimelineSample: View {
    let snapshot: TimelineSnapshot
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        VStack(spacing: 0) {
            Text(snapshot.title)
                .font(.headline)
                .padding(16)
            Divider()
            Text("KMP 联调 · \(snapshot.noteId)")
                .font(.caption)
                .foregroundColor(.secondary)
                .padding(20)
            Text(snapshot.text)
                .foregroundColor(.black)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 7)
                        .fill(scheme == .dark
                              ? Color(red: 0.21, green: 0.65, blue: 0.37)
                              : Color(red: 0.58, green: 0.93, blue: 0.41))
                )
                // 先限制气泡宽度，再将外层容器撑满并靠右。
                .frame(maxWidth: 290, alignment: .trailing)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.horizontal, 16)
            Spacer()
        }
        .background(Color(white: scheme == .dark ? 0.067 : 0.93).ignoresSafeArea())
    }
}

#if DEBUG
// Xcode 的启动参数加 -checkTimelineStore 即可验证 Swift Export StateFlow，不写入笔记。
@MainActor
private final class TimelineSubscriptionCheck {
    private var inputs: [String] = []
    private var waiter: CheckedContinuation<Void, Never>?

    func run() async {
        let store = timeline.IosTimeline.shared.create()
        precondition(store.state.value.input == "")
        // 弱引用避免异步订阅任务延长页面模型生命周期。
        func subscribe() -> Task<Void, Never> {
            Task { [weak self] in
                do {
                    for try await state in store.state.asAsyncSequence() {
                        MainActor.preconditionIsolated()
                        guard let self else { break }
                        self.inputs.append(state.input)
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
            if inputs.count >= count { return }
            await withCheckedContinuation { continuation in
                waiter = continuation
            }
        }
        let first = subscribe()
        await waitForCount(1)
        precondition(inputs == [""])
        first.cancel()
        first.cancel()
        await first.value
        store.changeInput(text: "重新进入")
        precondition(store.state.value.input == "重新进入")
        precondition(inputs.count == 1)
        let second = subscribe()
        await waitForCount(2)
        precondition(inputs == ["", "重新进入"])
        store.close()
        store.changeInput(text: "已关闭")
        await Task.yield()
        precondition(store.state.value.input == "重新进入")
        precondition(inputs.count == 2)
        // StateFlow 不会随 Store.close() 结束，调用方需显式取消收集任务。
        second.cancel()
        await second.value
        print("TS13 Swift Export OK")
    }
}
#endif
