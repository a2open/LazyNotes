import SwiftUI
import LazyNotesShared

// @main 是 iOS 应用入口。WindowGroup 为每个窗口构建根视图。
@main
struct LazyNotesApp: App {
    #if DEBUG
    private let runningCheck: Bool
    // 进程内各窗口共用，预览和时间线自检不访问钥匙串。
    private let accountStore: account.AccountStore?

    init() {
        runningCheck = ProcessInfo.processInfo.arguments.contains("-checkTimelineStore")
        let preview = ProcessInfo.processInfo.environment["XCODE_RUNNING_FOR_PREVIEWS"] == "1"
        accountStore = runningCheck || preview ? nil : account.IosAccount.shared.createDevelopmentStore()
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
                AppNavigation()
                    .environment(\.accountStore, accountStore)
            }
            #else
            AppNavigation()
            #endif
        }
    }
}

extension EnvironmentValues {
    /// 进程级账号会话协调器；Release 或预览环境为 `nil`（保持游客模式）。
    @Entry var accountStore: account.AccountStore?
}
