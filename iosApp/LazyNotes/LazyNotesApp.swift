import SwiftUI

// @main 是 iOS 应用入口。WindowGroup 为每个窗口构建根视图。
@main
struct LazyNotesApp: App {
    #if DEBUG
    private let runningCheck: Bool

    init() {
        runningCheck = ProcessInfo.processInfo.arguments.contains("-checkTimelineStore")
        if runningCheck {
            Task {
                await TimelineSubscriptionCheck().run()
            }
        }
    }
    #endif

    var body: some Scene {
        WindowGroup {
            #if DEBUG
            if runningCheck {
                Color.clear
            } else {
                TimelineRoute()
            }
            #else
            TimelineRoute()
            #endif
        }
    }
}
