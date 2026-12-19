import SwiftUI
import LazyNotesShared

// @main 是 iOS 应用入口。WindowGroup 为每个窗口构建根视图。
@main
struct LazyNotesApp: App {
    var body: some Scene {
        WindowGroup {
            // Kotlin object 在 Swift 中通过 .shared 访问，这里直接使用共享快照。
            TimelineSample(snapshot: TimelinePreview.shared.snapshot())
        }
    }
}

// 和 Compose 一样，用不可变输入描述界面。联调样例不持有可变业务状态。
struct TimelineSample: View {
    let snapshot: TimelineSnapshot
    @Environment(\.colorScheme) private var scheme

    var body: some View {
        VStack(spacing: 0) {
            Text(snapshot.title)
                .font(.headline)
                .padding(16)
            Divider()
            Text("KMP 联调 · \(snapshot.noteId)")
                .font(.caption)
                .foregroundColor(.secondary)
                .padding(20)
            Text(snapshot.text)
                .foregroundColor(.black)
                .padding(.horizontal, 12)
                .padding(.vertical, 10)
                .background(
                    RoundedRectangle(cornerRadius: 7)
                        .fill(scheme == .dark
                              ? Color(red: 0.21, green: 0.65, blue: 0.37)
                              : Color(red: 0.58, green: 0.93, blue: 0.41))
                )
                // 先限制气泡宽度，再将外层容器撑满并靠右。
                .frame(maxWidth: 290, alignment: .trailing)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.horizontal, 16)
            Spacer()
        }
        .background(Color(white: scheme == .dark ? 0.067 : 0.93).ignoresSafeArea())
    }
}
