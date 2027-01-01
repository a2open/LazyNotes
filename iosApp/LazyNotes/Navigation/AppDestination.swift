import Foundation

/// iOS `NavigationStack` 路由目标，仅携带值语义参数以便安全压栈与回退。
enum AppDestination: Hashable {
    case profile
    case profileInfo
    case settings
    case accountSecurity
    case auth(register: Bool)
    case tagManagement
    case search(initialTagId: String?)
}

/// 各页面共用的返回目标和结果契约。
enum AppCheckpoints {
    /// 返回时间线并定位搜索选中的笔记。
    static let timeline = NavigationCheckpoint<SelectedNoteResult>()
}
