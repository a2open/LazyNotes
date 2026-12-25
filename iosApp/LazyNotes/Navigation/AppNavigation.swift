import SwiftUI

/// 每个窗口独立持有导航路径与页面回传总线，业务结果契约由各页面自行收发。
struct AppNavigation: View {
    @State private var path: [AppDestination] = []
    @State private var resultBus = NavigationResultBus()

    var body: some View {
        NavigationStack(path: $path) {
            TimelineRoute(
                onOpenProfile: { path.append(.profile) },
                onOpenSearch: { path.append(.search(initialTagId: $0)) },
                onOpenChatInfo: { path.append(.chatInfo) }
            )
            .navigationDestination(for: AppDestination.self) { destination in
                switch destination {
                case .profile:
                    ProfileRoute(
                        onOpenProfileInfo: { path.append(.profileInfo) },
                        onOpenAuth: { path.append(.auth(register: $0)) },
                        onOpenSettings: { path.append(.settings) }
                    )
                case .profileInfo:
                    ProfileInfoRoute()
                case .settings:
                    SettingsRoute(
                        onOpenAccountSecurity: { path.append(.accountSecurity) }
                    )
                case .accountSecurity:
                    AccountSecurityRoute()
                case .auth(let register):
                    AuthRoute(register: register)
                case .chatInfo:
                    ChatInfoScreen(
                        onOpenSearch: { path.append(.search(initialTagId: nil)) },
                        onOpenTagManagement: { path.append(.tagManagement) }
                    )
                case .tagManagement:
                    TagManagementRoute(
                        onOpenTagSearch: { path.append(.search(initialTagId: $0)) }
                    )
                case .search(let initialTagId):
                    SearchRoute(
                        initialTagId: initialTagId,
                        onFinishToTimeline: { path.removeAll() }
                    )
                }
            }
        }
        .environment(\.navigationResultBus, resultBus)
    }
}
