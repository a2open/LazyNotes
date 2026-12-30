package com.lazynotes.android.ui.image

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.request.ImageResult
import coil3.request.crossfade

private const val MEMORY_CACHE_PERCENT = 0.15
private const val DISK_CACHE_MAX_SIZE_BYTES = 50L * 1024L * 1024L
private const val DISK_CACHE_DIR_NAME = "image_cache"

/**
 * 应用图片加载与缓存收口：
 * - 统一开启内存与磁盘缓存，供远程签名 URL 和本地图片共用；
 * - 远程图片在拦截器中统一剥离签名 query/fragment 作为磁盘与内存缓存键，业务层与组件无需透传缓存键；
 * - 统一关闭默认淡入，避免列表滚动复用头像时出现视觉闪烁。
 */
internal object AppImageCache {
    /** 创建进程共享的 Coil [ImageLoader]，供 `SingletonImageLoader.Factory` 调用。 */
    fun createImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(StableUrlCacheKeyInterceptor)
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve(DISK_CACHE_DIR_NAME))
                    .maxSizeBytes(DISK_CACHE_MAX_SIZE_BYTES)
                    .build()
            }
            .crossfade(false)
            .build()

    /** 将远程 HTTP(S) URL 规范化为去掉 query/fragment 的稳定缓存键；非远程 URL 返回 null。 */
    internal fun stableCacheKey(url: String): String? {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith(
                "http://",
                ignoreCase = true
            )
        ) {
            return null
        }
        return url.substringBefore('#').substringBefore('?').takeIf { it.isNotEmpty() }
    }
}

/** 远程图片统一按去掉临时签名参数的稳定 URL 路径缓存，使签名刷新后直接命中本地磁盘与内存缓存。 */
private object StableUrlCacheKeyInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val stableKey = (request.data as? String)?.let(AppImageCache::stableCacheKey)
        if (stableKey == null || (request.diskCacheKey != null && request.memoryCacheKey != null)) {
            return chain.proceed()
        }
        val size = chain.size
        val updated = request.newBuilder()
            .apply {
                if (request.diskCacheKey == null) diskCacheKey(stableKey)
                if (request.memoryCacheKey == null) memoryCacheKey("$stableKey@${size.width}x${size.height}")
            }
            .build()
        return chain.withRequest(updated).proceed()
    }
}
