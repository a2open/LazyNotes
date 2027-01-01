/// 独立运行导航测试，不初始化 SwiftUI 页面、账号或共享层数据库。
@main
@MainActor
enum AppNavigatorTests {
    static func main() {
        checkSearchReturn()
        checkNearestReceiver()
        checkRemovedReceiver()
        checkWindowIsolation()
        checkIndependentCheckpoints()
        checkOptionalResult()
        print("AppNavigatorTests OK")
    }

    // 从首页直达和从标签管理进入搜索，都只交付一次。普通返回不重复定位。
    private static func checkSearchReturn() {
        let navigator = AppNavigator()
        let timeline = AppCheckpoints.timeline
        let result = SelectedNoteResult(noteId: "note-1")
        precondition(navigator.activate(timeline) == nil)
        for path: [AppDestination] in [
            [.search(initialTagId: nil)],
            [.profile, .tagManagement, .search(initialTagId: "tag-1")],
        ] {
            navigator.path = path
            precondition(navigator.returnToCheckpoint(timeline, value: result))
            precondition(navigator.path.isEmpty)
            precondition(navigator.activate(timeline) == result)
            precondition(navigator.activate(timeline) == nil)
            navigator.path.append(.profile)
            navigator.path.removeLast()
            precondition(navigator.activate(timeline) == nil)
        }
    }

    // 同一个检查点在不同深度注册，先返回最近一层，再返回根页。
    private static func checkNearestReceiver() {
        let navigator = AppNavigator()
        let checkpoint = NavigationCheckpoint<String>()
        precondition(navigator.activate(checkpoint) == nil)
        navigator.path.append(.profile)
        precondition(navigator.activate(checkpoint) == nil)
        navigator.path.append(.tagManagement)
        precondition(navigator.returnToCheckpoint(checkpoint, value: "inner"))
        precondition(navigator.path == [.profile])
        precondition(navigator.activate(checkpoint) == "inner")
        precondition(navigator.returnToCheckpoint(checkpoint, value: "outer"))
        precondition(navigator.path.isEmpty)
        precondition(navigator.activate(checkpoint) == "outer")
    }

    // 同深度换页后，旧页面及其未消费的结果一起失效。
    private static func checkRemovedReceiver() {
        let navigator = AppNavigator()
        let checkpoint = NavigationCheckpoint<String>()
        navigator.path = [.profile]
        precondition(navigator.activate(checkpoint) == nil)
        navigator.path.append(.profileInfo)
        precondition(navigator.returnToCheckpoint(checkpoint, value: "old"))
        navigator.path = [.settings, .accountSecurity]
        precondition(!navigator.returnToCheckpoint(checkpoint, value: "new"))
        precondition(navigator.path == [.settings, .accountSecurity])
        navigator.path = [.profile]
        precondition(navigator.activate(checkpoint) == nil)
    }

    private static func checkWindowIsolation() {
        let first = AppNavigator()
        let second = AppNavigator()
        let target = AppCheckpoints.timeline
        let result = SelectedNoteResult(noteId: "note-2")
        precondition(first.activate(target) == nil)
        second.path = [.search(initialTagId: nil)]
        precondition(!second.returnToCheckpoint(target, value: result))
        precondition(second.path == [.search(initialTagId: nil)])
        second.path = []
        precondition(second.activate(target) == nil)
    }

    // 同种结果类型的检查点按各自的标识独立接收。
    private static func checkIndependentCheckpoints() {
        let navigator = AppNavigator()
        let first = NavigationCheckpoint<String>()
        let second = NavigationCheckpoint<String>()
        precondition(navigator.activate(first) == nil)
        precondition(navigator.activate(second) == nil)
        navigator.path.append(.profile)
        precondition(navigator.returnToCheckpoint(second, value: "target"))
        precondition(navigator.activate(first) == nil)
        precondition(navigator.activate(second) == "target")
        precondition(navigator.activate(second) == nil)
    }

    // 空值是可选类型的合法结果，和未投递结果有不同语义。
    private static func checkOptionalResult() {
        let navigator = AppNavigator()
        let checkpoint = NavigationCheckpoint<String?>()
        precondition(navigator.activate(checkpoint) == nil)
        navigator.path.append(.profile)
        precondition(navigator.returnToCheckpoint(checkpoint, value: nil))
        precondition(navigator.activate(checkpoint) == .some(nil))
        precondition(navigator.activate(checkpoint) == nil)
    }
}
