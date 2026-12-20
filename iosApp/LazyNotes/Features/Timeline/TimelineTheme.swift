import SwiftUI
import UIKit

/// 时间线页面配色 token，随系统浅深色自动解析，与 Android 及原型 LazyNotes.html 保持一致。
struct TimelinePalette: Sendable {
    let background: Color
    let bar: Color
    let surface: Color
    let ink: Color
    let muted: Color
    let divider: Color
    let bubble: Color
    let bubbleInk: Color
    let primary: Color
    let highlight: Color
    let avatarBackground: Color
    let avatarInk: Color
    let menuBackground: Color
    let menuInk: Color
    let danger: Color

    static let standard = TimelinePalette(
        background: .dynamic(light: 0xEDEDED, dark: 0x111111),
        bar: .dynamic(light: 0xF7F7F7, dark: 0x1C1C1C),
        surface: .dynamic(light: 0xFFFFFF, dark: 0x232323),
        ink: .dynamic(light: 0x181818, dark: 0xEEEEEE),
        muted: .dynamic(light: 0x777777, dark: 0xAAAAAA),
        divider: .dynamic(
            light: UIColor.black.withAlphaComponent(0.10),
            dark: UIColor.white.withAlphaComponent(0.16)
        ),
        bubble: .dynamic(light: 0x95EC69, dark: 0x36A65E),
        bubbleInk: Color(hex: 0x111111),
        primary: Color(hex: 0x07B660),
        highlight: Color(hex: 0x08B368),
        avatarBackground: Color(hex: 0xF7CD77),
        avatarInk: Color(hex: 0x4F3B1F),
        menuBackground: Color(hex: 0x414141),
        menuInk: .white,
        danger: Color(hex: 0xE84444)
    )
}

extension EnvironmentValues {
    /// 默认注入自适应浅深色的时间线配色，便于组件与 `#Preview` 免透传使用。
    @Entry var timelinePalette: TimelinePalette = .standard
}

private extension Color {
    init(hex: UInt32) {
        self.init(uiColor: UIColor(hex: hex))
    }

    static func dynamic(light: UInt32, dark: UInt32) -> Color {
        dynamic(light: UIColor(hex: light), dark: UIColor(hex: dark))
    }

    static func dynamic(light: UIColor, dark: UIColor) -> Color {
        Color(uiColor: UIColor { traits in
            traits.userInterfaceStyle == .dark ? dark : light
        })
    }
}

private extension UIColor {
    convenience init(hex: UInt32) {
        let r = CGFloat((hex >> 16) & 0xFF) / 255.0
        let g = CGFloat((hex >> 8) & 0xFF) / 255.0
        let b = CGFloat(hex & 0xFF) / 255.0
        self.init(red: r, green: g, blue: b, alpha: 1.0)
    }
}
