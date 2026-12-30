import Foundation
import Nuke

/// 应用图片加载与缓存收口：
/// - 禁用 `URLCache` 避免二次落盘，统一由 Nuke `DataCache`（磁盘）与 `ImageCache`（内存）管理；
/// - 远程图片在代理中统一剥离签名 query/fragment 作为磁盘与内存缓存键，业务层与组件无需透传缓存键。
enum AppImageCache {
    private static let diskCacheName = "com.lazynotes.imageCache"
    private static let diskCacheSizeLimit = 50 * 1024 * 1024
    private static let cacheKeyDelegate = StableUrlCacheKeyDelegate()

    /// 进程共享的 Nuke 图片加载管线，同时启用内存缓存与磁盘缓存。
    static let pipeline: ImagePipeline = {
        let sessionConfiguration = URLSessionConfiguration.ephemeral
        sessionConfiguration.urlCache = nil

        var configuration = ImagePipeline.Configuration()
        configuration.dataLoader = DataLoader(configuration: sessionConfiguration)
        let dataCache = try? DataCache(name: diskCacheName)
        dataCache?.sizeLimit = diskCacheSizeLimit
        configuration.dataCache = dataCache
        configuration.dataCachePolicy = .storeOriginalData
        configuration.imageCache = ImageCache()
        return ImagePipeline(configuration: configuration, delegate: cacheKeyDelegate)
    }()

    /// 将远程 HTTP(S) URL 规范化为去掉 query/fragment 的稳定缓存键；非远程 URL 返回 `nil`。
    static func stableCacheKey(for url: URL) -> String? {
        guard let scheme = url.scheme?.lowercased(),
            scheme == "https" || scheme == "http"
        else {
            return nil
        }
        var components = URLComponents(url: url, resolvingAgainstBaseURL: false)
        components?.query = nil
        components?.fragment = nil
        return components?.string
    }
}

/// 远程图片统一按去掉临时签名参数的稳定 URL 路径缓存，使签名刷新后直接命中本地磁盘与内存缓存。
private final class StableUrlCacheKeyDelegate: ImagePipeline.Delegate {
    func cacheKey(for request: ImageRequest, pipeline: ImagePipeline) -> String? {
        guard let url = request.url else { return nil }
        return AppImageCache.stableCacheKey(for: url)
    }
}
