import SwiftUI
import UIKit

/// 应用配色 token，随系统浅深色自动解析，与 Android 及原型 LazyNotes.html 保持一致。
struct TimelineColors: Sendable {
    /// 页面底层背景色。
    let background: Color
    /// 顶栏与底栏背景色。
    let bar: Color
    /// 卡片、列表行与横幅表面色。
    let surface: Color
    /// 主文本与常规图标色。
    let ink: Color
    /// 辅助说明文本与次要图标色。
    let muted: Color
    /// 分隔线颜色。
    let divider: Color
    /// 笔记气泡背景色。
    let bubble: Color
    /// 笔记气泡正文色。
    let bubbleInk: Color
    /// 气泡内标签文字色。
    let bubbleTag: Color
    /// 气泡内标签背景色。
    let bubbleTagBackground: Color
    /// 主品牌强调色（发送、确认、加载进度与聚焦边框）。
    let primary: Color
    /// 定位高亮描边与编辑态提示色。
    let highlight: Color
    /// 文字链接、选中标签与操作按钮前景色。
    let link: Color
    /// 选中态标签胶囊背景色。
    let chipBackground: Color
    /// 头像圆形背景色。
    let avatarBackground: Color
    /// 头像前景文字色。
    let avatarInk: Color
    /// 长按悬浮菜单背景色。
    let menuBackground: Color
    /// 长按悬浮菜单文字与图标色。
    let menuInk: Color
    /// 错误提示与危险操作配色。
    let danger: Color

    /// 随系统浅深色自动解析的默认配色。
    static let standard = TimelineColors(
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
        bubbleTag: .dynamic(light: 0x175A44, dark: 0xE4FFEF),
        bubbleTagBackground: .dynamic(
            light: UIColor.black.withAlphaComponent(0.08),
            dark: UIColor.black.withAlphaComponent(0.18)
        ),
        primary: Color(hex: 0x07B660),
        highlight: Color(hex: 0x08B368),
        link: .dynamic(light: 0x168054, dark: 0x68D8A1),
        chipBackground: .dynamic(light: 0xE1F4E8, dark: 0x214833),
        avatarBackground: Color(hex: 0xF7CD77),
        avatarInk: Color(hex: 0x4F3B1F),
        menuBackground: Color(hex: 0x414141),
        menuInk: .white,
        danger: Color(hex: 0xE84444)
    )
}

extension EnvironmentValues {
    /// 默认注入自适应浅深色的时间线配色，便于组件与 `#Preview` 免透传使用。
    @Entry var timelineColors: TimelineColors = .standard
}

private extension Color {
    init(hex: UInt32) {
        self.init(uiColor: UIColor(hex: hex))
    }

    static func dynamic(light: UInt32, dark: UInt32) -> Color {
        dynamic(light: UIColor(hex: light), dark: UIColor(hex: dark))
    }

    static func dynamic(light: UIColor, dark: UIColor) -> Color {
        Color(
            uiColor: UIColor { traits in
                traits.userInterfaceStyle == .dark ? dark : light
            }
        )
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
