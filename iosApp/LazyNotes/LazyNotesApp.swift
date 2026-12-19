import SwiftUI
import LazyNotesShared

// @main 是 iOS 应用入口。WindowGroup 为每个窗口构建根视图。
@main
struct LazyNotesApp: App {
    #if DEBUG
    init() {
        if ProcessInfo.processInfo.arguments.contains("-checkTimelineStore") {
            TimelineSubscriptionCheck().run()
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
// Xcode 的启动参数加 -checkTimelineStore 即可验证 Swift Export，不写入笔记。
@MainActor
private final class TimelineSubscriptionCheck {
    private var inputs: [String] = []

    func run() {
        let store = timeline.IosTimeline.shared.create()
        // Store 持有回调，弱引用避免页面模型和订阅互相持有。
        func subscribe() -> timeline.TimelineSubscription {
            store.watch { [weak self] state in
                MainActor.preconditionIsolated()
                self?.inputs.append(state.input)
            }
        }
        let first = subscribe()
        precondition(inputs == [""])
        first.cancel()
        first.cancel()
        store.changeInput(text: "重新进入")
        precondition(inputs.count == 1)
        let second = subscribe()
        precondition(inputs == ["", "重新进入"])
        store.close()
        store.changeInput(text: "已关闭")
        precondition(inputs.count == 2)
        second.cancel()
        print("TS13 Swift Export OK")
    }
}
#endif
