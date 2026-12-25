import Foundation

/// iOS `NavigationStack` 路由目标，仅携带值语义参数以便安全压栈与回退。
enum AppDestination: Hashable {
    case profile
    case profileInfo
    case settings
    case accountSecurity
    case auth(register: Bool)
    case chatInfo
    case tagManagement
    case search(initialTagId: String?)
}
