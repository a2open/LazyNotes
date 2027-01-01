import SwiftUI

/// 每个窗口独立持有导航器，业务页面自行声明和接收检查点结果。
struct AppNavigation: View {
    @StateObject private var navigator = AppNavigator()

    var body: some View {
        NavigationStack(path: $navigator.path) {
            TimelineRoute(
                onOpenProfile: { navigator.path.append(.profile) },
                onOpenSearch: { navigator.path.append(.search(initialTagId: $0)) }
            )
            .navigationDestination(for: AppDestination.self) { destination in
                switch destination {
                case .profile:
                    ProfileRoute(
                        onOpenProfileInfo: { navigator.path.append(.profileInfo) },
                        onOpenAuth: { navigator.path.append(.auth(register: $0)) },
                        onOpenSearch: { navigator.path.append(.search(initialTagId: nil)) },
                        onOpenTagManagement: { navigator.path.append(.tagManagement) },
                        onOpenSettings: { navigator.path.append(.settings) }
                    )
                case .profileInfo:
                    ProfileInfoRoute()
                case .settings:
                    SettingsRoute(
                        onOpenAccountSecurity: { navigator.path.append(.accountSecurity) }
                    )
                case .accountSecurity:
                    AccountSecurityRoute()
                case .auth(let register):
                    AuthRoute(register: register)
                case .tagManagement:
                    TagManagementRoute(
                        onOpenTagSearch: { navigator.path.append(.search(initialTagId: $0)) }
                    )
                case .search(let initialTagId):
                    SearchRoute(initialTagId: initialTagId)
                }
            }
        }
        .environmentObject(navigator)
    }
}
