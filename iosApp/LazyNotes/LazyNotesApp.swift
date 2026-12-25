import SwiftUI
import LazyNotesShared

// @main 是 iOS 应用入口。WindowGroup 为每个窗口构建根视图。
@main
struct LazyNotesApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @State private var wasBackground = false
    @State private var navigation: account.SessionNavigationState?
    @State private var guestMergeDialog: account.GuestMergeDialogState?
    private let runningCheck: Bool
    // 进程内各窗口共用，预览和调试自检不访问钥匙串。
    private let accountStore: account.AccountStore?

    init() {
        #if DEBUG
        let check = ProcessInfo.processInfo.arguments.contains("-checkTimelineStore")
        #else
        let check = false
        #endif
        runningCheck = check
        let preview = ProcessInfo.processInfo.environment["XCODE_RUNNING_FOR_PREVIEWS"] == "1"
        let store = check || preview ? nil : account.IosAccount.shared.createDevelopmentStore()
        accountStore = store
        _navigation = State(initialValue: store?.navigation.value)
        _guestMergeDialog = State(initialValue: store?.guestMergeDialog.value)
        #if DEBUG
        if check {
            Task {
                await TimelineSubscriptionCheck().run()
            }
        }
        #endif
    }

    var body: some Scene {
        WindowGroup {
            if runningCheck {
                Color.clear
            } else {
                ZStack {
                    if navigation?.isSessionReady == false {
                        // 在创建时间线和订阅数据库前等本机凭据，不等待网络认证。
                        TimelineColors.standard.background.ignoresSafeArea()
                    } else {
                        AppNavigation()
                            .environment(\.accountStore, accountStore)
                            .id(navigation?.sessionKey)
                    }
                }
                .modifier(
                    GuestMergeAlertModifier(
                        dialog: guestMergeDialog,
                        onDismiss: { accountStore?.dismissGuestMerge() },
                        onConfirm: { accountStore?.confirmGuestMerge() }
                    )
                )
                .onChange(of: scenePhase) { _, phase in
                    // 仅从后台真正返回前台时唤醒同步，避免冷启动重复触发或关闭相册/通知栏误触发。
                    if phase == .background {
                        wasBackground = true
                    } else if phase == .active && wasBackground {
                        wasBackground = false
                        accountStore?.requestSync()
                    }
                }
                .task {
                    await accountStore?.navigation.observe { navigation = $0 }
                }
                .task {
                    await accountStore?.guestMergeDialog.observe { next in
                        guestMergeDialog = next
                    }
                }
                .task {
                    guard let store = accountStore else { return }
                    await NetworkSyncMonitor.observeRecovery {
                        store.requestSync()
                    }
                }
            }
        }
    }
}

extension EnvironmentValues {
    /// 进程级账号会话协调器；预览或调试自检环境为 `nil`（保持游客模式）。
    @Entry var accountStore: account.AccountStore?
}
