import Nuke
import NukeUI
import SwiftUI

/// 用 Nuke 加载网络或本地图片。
struct AppImage<Placeholder: View>: View {
    /// HTTP(S) 地址或本地文件路径。
    let source: String?
    /// 以像素指定解码后的最大边长，传正数时降采样，传 `nil` 时按原尺寸解码。
    let targetMaxPixelSize: CGFloat?
    let contentMode: ContentMode
    /// 来源为 `nil` 或空白、加载中及加载失败时共用此占位视图。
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
