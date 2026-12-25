import Foundation
import ImageIO
import UniformTypeIdentifiers
import Observation
import LazyNotesShared

/// 个人主页视图模型：订阅共享层 `ProfileStore`，页面销毁时在主线程释放 Store。
@MainActor
@Observable
final class ProfileViewModel {
    private let store: profile.ProfileStore
    private(set) var state: profile.ProfileState

    init(accountStore: account.AccountStore? = nil) {
        let created = profile.IosProfile.shared.create(accountStore: accountStore, onRequestSync: { accountStore?.requestSync() })
        self.store = created
        self.state = created.state.value
    }

    isolated deinit {
        store.close()
    }

    /// 持续收集个人主页状态流，随所属视图 `.task` 取消自动退订。
    func observe() async {
        await store.state.observe { next in
            state = next
        }
    }

    func openNicknameEditor() { store.openNicknameEditor() }
    func updateNicknameDraft(_ text: String) { store.updateNicknameDraft(input: text) }
    func dismissNicknameEditor() { store.dismissNicknameEditor() }
    func saveNickname() { store.saveNickname() }
    /// 请求当前会话立即同步。
    func requestManualSync() { store.requestManualSync() }
    func retryStats() { store.retryStats() }
    func requestSignOut() { store.requestSignOut() }
    func dismissSignOutDialog() { store.dismissSignOutDialog() }
    func confirmSignOut() { store.confirmSignOut() }
    func requestDeleteAccount() { store.requestDeleteAccount() }
    func dismissDeleteAccountDialog() { store.dismissDeleteAccountDialog() }
    func sendDeleteCode() { store.sendDeleteCode() }
    func updateDeleteCode(_ input: String) { store.updateDeleteCode(input: input) }
    func confirmDeleteAccount() { store.confirmDeleteAccount() }

    /// 后台生成头像缩略图，失败时沿用共享层的错误提示。
    func replaceAvatar(imageData: Data?) async {
        let path = await Self.cacheAvatarThumbnail(imageData)
        store.replaceAvatar(sourcePath: path ?? "")
    }

    // 解码时直接缩小并应用照片方向，避免为小头像分配原图像素缓冲区。
    @concurrent
    private static func cacheAvatarThumbnail(_ data: Data?) async -> String? {
        guard let data, let source = CGImageSourceCreateWithData(data as CFData, nil) else { return nil }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: 512
        ]
        let buffer = NSMutableData()
        guard let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary),
              let jpeg = CGImageDestinationCreateWithData(
                buffer, UTType.jpeg.identifier as CFString, 1, nil
              ) else { return nil }
        CGImageDestinationAddImage(jpeg, image, nil)
        guard CGImageDestinationFinalize(jpeg) else { return nil }
        let directory = URL.cachesDirectory.appending(path: "avatars", directoryHint: .isDirectory)
        let file = directory.appending(path: "avatar_\(UUID().uuidString).jpg")
        do {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            try buffer.write(to: file, options: .atomic)
            return file.path
        } catch {
            return nil
        }
    }
}
