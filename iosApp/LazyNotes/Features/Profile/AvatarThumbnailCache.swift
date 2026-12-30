import Foundation
import ImageIO
import UniformTypeIdentifiers

/// 头像缩略图本地缓存工具：解码时直接按最长边 512 像素缩放并应用照片方向，避免分配原图像素缓冲区。
enum AvatarThumbnailCache {
    /// 将选中的图片数据写入 `Caches/avatars`，成功返回绝对路径，失败返回 `nil`。
    @concurrent
    static func store(_ data: Data?) async -> String? {
        guard let data, let source = CGImageSourceCreateWithData(data as CFData, nil) else {
            return nil
        }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: 512,
        ]
        let buffer = NSMutableData()
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary),
            let jpeg = CGImageDestinationCreateWithData(
                buffer,
                UTType.jpeg.identifier as CFString,
                1,
                nil
            )
        else { return nil }
        CGImageDestinationAddImage(jpeg, image, nil)
        guard CGImageDestinationFinalize(jpeg) else { return nil }
        let directory = URL.cachesDirectory.appending(path: "avatars", directoryHint: .isDirectory)
        let file = directory.appending(path: "avatar_\(UUID().uuidString).jpg")
        do {
            try FileManager.default.createDirectory(
                at: directory,
                withIntermediateDirectories: true
            )
            try buffer.write(to: file, options: .atomic)
            return file.path
        } catch {
            return nil
        }
    }
}
