import Nuke
import NukeUI
import SwiftUI

/// 通用图片展示组件，统一收口 Nuke 网络/本地加载、ImageIO 按尺寸降采样、共享缓存与占位回退。
struct AppImage<Placeholder: View>: View {
    /// 图片来源（`https://` / `http://` 远程地址或本地文件路径）；为 `nil` 或空白时直接展示占位视图。
    let source: String?
    /// 目标解码最大边长（像素）；传入正数时通过 ImageIO 缩略图管线按该尺寸降采样，为 `nil` 时按原尺寸解码。
    let targetMaxPixelSize: CGFloat?
    /// 图片填充模式，默认 `.fill`。
    let contentMode: ContentMode
    /// 来源为空、加载中或解码失败时展示的占位视图。
    @ViewBuilder let placeholder: () -> Placeholder

    init(
        source: String?,
        targetMaxPixelSize: CGFloat? = nil,
        contentMode: ContentMode = .fill,
        @ViewBuilder placeholder: @escaping () -> Placeholder
    ) {
        self.source = source
        self.targetMaxPixelSize = targetMaxPixelSize
        self.contentMode = contentMode
        self.placeholder = placeholder
    }

    var body: some View {
        if let request = makeRequest() {
            LazyImage(request: request) { state in
                if let image = state.image {
                    image
                        .resizable()
                        .aspectRatio(contentMode: contentMode)
                } else {
                    placeholder()
                }
            }
            .pipeline(AppImageCache.pipeline)
        } else {
            placeholder()
        }
    }

    private func makeRequest() -> ImageRequest? {
        guard let trimmed = source?.trimmingCharacters(in: .whitespacesAndNewlines),
            !trimmed.isEmpty
        else {
            return nil
        }
        let lowercased = trimmed.lowercased()
        let url: URL
        if lowercased.hasPrefix("https://") || lowercased.hasPrefix("http://") {
            guard let remoteUrl = URL(string: trimmed) else { return nil }
            url = remoteUrl
        } else {
            url = URL(fileURLWithPath: trimmed)
        }
        var request = ImageRequest(url: url)
        if let maxPixels = targetMaxPixelSize, maxPixels > 0 {
            request.thumbnail = ImageRequest.ThumbnailOptions(maxPixelSize: maxPixels)
        }
        return request
    }
}

#Preview("通用图片占位 · 浅色") {
    AppImage(source: nil) {
        RoundedRectangle(cornerRadius: 8, style: .continuous)
            .fill(TimelineColors.standard.avatarBackground)
    }
    .frame(width: 56, height: 56)
    .padding(16)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.light)
}

#Preview("通用图片占位 · 深色") {
    AppImage(source: nil) {
        RoundedRectangle(cornerRadius: 8, style: .continuous)
            .fill(TimelineColors.standard.avatarBackground)
    }
    .frame(width: 56, height: 56)
    .padding(16)
    .background(TimelineColors.standard.background)
    .preferredColorScheme(.dark)
}
