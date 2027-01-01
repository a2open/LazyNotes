import LazyNotesShared
import SwiftUI

/// 按页面状态切换内容。`.success` 靠左上对齐，其余状态居中。
struct StateLayout<
    Content: View,
    Loading: View,
    Failure: View,
    Empty: View
>: View {
    let state: ViewState
    /// 默认纵向铺满剩余空间，弹层内可设为 `false` 以适应内容高度。
    let fillsAvailableSpace: Bool
    private let loading: () -> Loading
    private let failure: () -> Failure
    private let empty: () -> Empty
    private let content: () -> Content

    /// 为四种状态分别提供自定义视图。
    init(
        state: ViewState,
        fillsAvailableSpace: Bool = true,
        @ViewBuilder loading: @escaping () -> Loading,
        @ViewBuilder failure: @escaping () -> Failure,
        @ViewBuilder empty: @escaping () -> Empty,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.state = state
        self.fillsAvailableSpace = fillsAvailableSpace
        self.loading = loading
        self.failure = failure
        self.empty = empty
        self.content = content
    }

    var body: some View {
        Group {
            switch state {
            case .loading:
                loading()
            case .failure:
                failure()
            case .empty:
                empty()
            case .success:
                content()
            }
        }
        .frame(
            maxWidth: .infinity,
            maxHeight: fillsAvailableSpace ? .infinity : nil,
            alignment: state == .success ? .topLeading : .center
        )
    }
}

extension StateLayout where Loading == StateLoadingView, Failure == StateFailureView {
    /// 复用默认加载与失败视图，按页面定制空态与正常内容。
    /// - Parameter onRetry: 失败态重试回调；为 `nil` 时隐藏重试按钮。
    init(
        state: ViewState,
        fillsAvailableSpace: Bool = true,
        onRetry: (() -> Void)? = nil,
        @ViewBuilder empty: @escaping () -> Empty,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.init(
            state: state,
            fillsAvailableSpace: fillsAvailableSpace,
            loading: { StateLoadingView() },
            failure: { StateFailureView(onRetry: onRetry) },
            empty: empty,
            content: content
        )
    }
}

extension StateLayout
where Loading == StateLoadingView, Failure == StateFailureView, Empty == StateEmptyView<EmptyView> {
    /// 使用默认占位视图，空态显示「暂无内容」。
    /// - Parameter onRetry: 失败态重试回调；为 `nil` 时隐藏重试按钮。
    init(
        state: ViewState,
        fillsAvailableSpace: Bool = true,
        onRetry: (() -> Void)? = nil,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.init(
            state: state,
            fillsAvailableSpace: fillsAvailableSpace,
            loading: { StateLoadingView() },
            failure: { StateFailureView(onRetry: onRetry) },
            empty: { StateEmptyView(description: "暂无内容") },
            content: content
        )
    }
}

extension StateLayout where Empty == StateEmptyView<EmptyView> {
    /// 自定义加载与失败视图，空态显示「暂无内容」。
    init(
        state: ViewState,
        fillsAvailableSpace: Bool = true,
        @ViewBuilder loading: @escaping () -> Loading,
        @ViewBuilder failure: @escaping () -> Failure,
        @ViewBuilder content: @escaping () -> Content
    ) {
        self.init(
            state: state,
            fillsAvailableSpace: fillsAvailableSpace,
            loading: loading,
            failure: failure,
            empty: { StateEmptyView(description: "暂无内容") },
            content: content
        )
    }
}

/// 默认加载指示器。
struct StateLoadingView: View {
    @Environment(\.timelineColors) private var palette

    var body: some View {
        ProgressView()
            .tint(palette.primary)
    }
}

/// 居中展示读取失败提示。
struct StateFailureView: View {
    let message: String
    let retryLabel: String
    /// 为 `nil` 时隐藏重试按钮。
    let onRetry: (() -> Void)?

    @Environment(\.timelineColors) private var palette

    init(
        message: String = "加载失败，点击重试",
        retryLabel: String = "重试",
        onRetry: (() -> Void)? = nil
    ) {
        self.message = message
        self.retryLabel = retryLabel
        self.onRetry = onRetry
    }

    var body: some View {
        VStack(spacing: 12) {
            Text(message)
                .font(.system(size: 15))
                .foregroundStyle(palette.danger)
                .multilineTextAlignment(.center)
            if let onRetry {
                Button(retryLabel, action: onRetry)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(palette.primary)
            }
        }
        .padding(32)
    }
}

/// 空态可在说明下方提供引导操作。
struct StateEmptyView<Icon: View>: View {
    /// 主标题文案，为 `nil` 时不渲染。
    let title: String?
    /// 辅助说明文案，为 `nil` 时不渲染。
    let description: String?
    /// 仅当文案与 `onAction` 均非 `nil` 时显示按钮。
    let actionLabel: String?
    let onAction: (() -> Void)?
    private let icon: () -> Icon

    @Environment(\.timelineColors) private var palette

    /// 创建带可选顶部图标插槽的空态视图。
    init(
        title: String? = nil,
        description: String? = nil,
        actionLabel: String? = nil,
        onAction: (() -> Void)? = nil,
        @ViewBuilder icon: @escaping () -> Icon
    ) {
        self.title = title
        self.description = description
        self.actionLabel = actionLabel
        self.onAction = onAction
        self.icon = icon
    }

    var body: some View {
        VStack(spacing: 0) {
            if Icon.self != EmptyView.self {
                icon()
                    .padding(.bottom, title != nil || description != nil ? 14 : 0)
            }
            if let title {
                Text(title)
                    .font(.system(size: 18, weight: .semibold))
                    .foregroundStyle(palette.ink)
                    .multilineTextAlignment(.center)
            }
            if let description {
                Text(description)
                    .font(.system(size: title == nil ? 15 : 14))
                    .foregroundStyle(palette.muted)
                    .multilineTextAlignment(.center)
                    .padding(.top, title == nil ? 0 : 6)
            }
            if let actionLabel, let onAction {
                Button(actionLabel, action: onAction)
                    .font(.system(size: 15, weight: .medium))
                    .foregroundStyle(palette.link)
                    .padding(.top, 10)
            }
        }
        .padding(.horizontal, 32)
        .padding(.vertical, 24)
    }
}

extension StateEmptyView where Icon == EmptyView {
    /// 无图标的空态视图便捷构造器。
    init(
        title: String? = nil,
        description: String? = nil,
        actionLabel: String? = nil,
        onAction: (() -> Void)? = nil
    ) {
        self.init(
            title: title,
            description: description,
            actionLabel: actionLabel,
            onAction: onAction,
            icon: { EmptyView() }
        )
    }
}

/// 已有旧数据但读取失败时的顶部重试横幅，点击触发重新加载。
struct ReadErrorBanner: View {
    let message: String
    let onRetry: () -> Void

    @Environment(\.timelineColors) private var palette

    init(
        message: String = "加载失败，点击重试",
        onRetry: @escaping () -> Void
    ) {
        self.message = message
        self.onRetry = onRetry
    }

    var body: some View {
        VStack(spacing: 0) {
            Button(action: onRetry) {
                Text(message)
                    .font(.system(size: 13))
                    .foregroundStyle(palette.danger)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 10)
            }
            .background(palette.surface)
            Rectangle()
                .fill(palette.divider)
                .frame(height: 0.5)
        }
    }
}

#Preview("加载态 · 浅色") {
    StateLayout(state: .loading) { EmptyView() }
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.light)
}

#Preview("加载态 · 深色") {
    StateLayout(state: .loading) { EmptyView() }
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.dark)
}

#Preview("失败态 · 浅色") {
    StateLayout(state: .failure, onRetry: {}) { EmptyView() }
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.light)
}

#Preview("失败态 · 深色") {
    StateLayout(state: .failure, onRetry: {}) { EmptyView() }
        .background(TimelineColors.standard.background)
        .preferredColorScheme(.dark)
}

#Preview("空态 · 浅色") {
    StateLayout(state: .empty) {
        StateEmptyView(
            title: "暂无内容",
            description: "这里还没有可展示的数据。",
            actionLabel: "刷新",
            onAction: {}
        )
    } content: {
        EmptyView()
    }
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("成功态与重试横幅 · 深色") {
    VStack(spacing: 0) {
        ReadErrorBanner(onRetry: {})
        StateLayout(state: .success) {
            Text("正常内容区域")
                .font(.system(size: 15))
                .foregroundStyle(TimelineColors.standard.ink)
                .padding(16)
        }
    }
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}
