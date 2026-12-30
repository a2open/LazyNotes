import Combine
import SwiftUI

/// 无缓存的一次性 UI 事件只读句柄：仅供视图订阅，禁止视图层反向发射。
@MainActor
struct UiEvents<Event> {
    fileprivate let subject: PassthroughSubject<Event, Never>

    /// 供 `#Preview` 或无需事件的纯展示场景使用的空通道。
    static var empty: UiEvents<Event> {
        UiEvents(subject: PassthroughSubject())
    }
}

/// 供 ViewModel 持有的无缓存一次性事件发射器：
/// 仅在视图挂载期间投递，无活跃订阅者时直接丢弃，不缓冲、不重放。
@MainActor
final class UiEventEmitter<Event> {
    private let subject = PassthroughSubject<Event, Never>()

    /// 暴露给视图的只读事件句柄，底层引用固定，避免视图重绘时重复退订与重订阅。
    let events: UiEvents<Event>

    init() {
        self.events = UiEvents(subject: subject)
    }

    /// 在主线程发射一条一次性事件；无活跃订阅者时直接丢弃。
    func send(_ event: Event) {
        subject.send(event)
    }
}

extension View {
    /// 订阅无缓存的一次性 UI 事件，随视图卸载自动退订。
    /// - Parameters:
    ///   - events: ViewModel 暴露的只读一次性事件句柄。
    ///   - action: 在主线程消费事件的回调，仅在视图挂载期间触发。
    @MainActor
    func onEvent<Event>(
        _ events: UiEvents<Event>,
        perform action: @escaping @MainActor (Event) -> Void
    ) -> some View {
        onReceive(events.subject) { event in
            // 仅由 @MainActor 的 UiEventEmitter.send 同步发射，交付必在主线程。
            MainActor.assumeIsolated {
                action(event)
            }
        }
    }
}
