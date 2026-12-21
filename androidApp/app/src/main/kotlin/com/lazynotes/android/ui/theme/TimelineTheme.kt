package com.lazynotes.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 应用配色 token，与原型 LazyNotes.html 的浅色/深色主题保持一致。 */
@Immutable
data class TimelineColors(
    /** 页面底层背景色。 */
    val background: Color,
    /** 顶栏与底栏背景色。 */
    val bar: Color,
    /** 卡片、列表行与横幅表面色。 */
    val surface: Color,
    /** 主文本与常规图标色。 */
    val ink: Color,
    /** 辅助说明文本与次要图标色。 */
    val muted: Color,
    /** 分隔线颜色。 */
    val divider: Color,
    /** 笔记气泡背景色。 */
    val bubble: Color,
    /** 笔记气泡正文色。 */
    val bubbleInk: Color,
    /** 气泡内标签文字色。 */
    val bubbleTag: Color,
    /** 气泡内标签背景色。 */
    val bubbleTagBackground: Color,
    /** 主品牌强调色（发送、确认、加载进度与聚焦边框）。 */
    val primary: Color,
    /** 定位高亮描边与编辑态提示色。 */
    val highlight: Color,
    /** 文字链接、选中标签与操作按钮前景色。 */
    val link: Color,
    /** 选中态标签胶囊背景色。 */
    val chipBackground: Color,
    /** 头像圆形背景色。 */
    val avatarBackground: Color,
    /** 长按悬浮菜单背景色。 */
    val menuBackground: Color,
    /** 长按悬浮菜单文字与图标色。 */
    val menuInk: Color,
    /** 错误提示与危险操作配色。 */
    val danger: Color,
)

private val LightTimelineColors = TimelineColors(
    background = Color(0xFFEDEDED),
    bar = Color(0xFFF7F7F7),
    surface = Color(0xFFFFFFFF),
    ink = Color(0xFF181818),
    muted = Color(0xFF777777),
    divider = Color(0x1A000000),
    bubble = Color(0xFF95EC69),
    bubbleInk = Color(0xFF111111),
    bubbleTag = Color(0xFF175A44),
    bubbleTagBackground = Color(0x14000000),
    primary = Color(0xFF07B660),
    highlight = Color(0xFF08B368),
    link = Color(0xFF168054),
    chipBackground = Color(0xFFE1F4E8),
    avatarBackground = Color(0xFFF7CD77),
    menuBackground = Color(0xFF414141),
    menuInk = Color(0xFFFFFFFF),
    danger = Color(0xFFE84444),
)

private val DarkTimelineColors = TimelineColors(
    background = Color(0xFF111111),
    bar = Color(0xFF1C1C1C),
    surface = Color(0xFF232323),
    ink = Color(0xFFEEEEEE),
    muted = Color(0xFFAAAAAA),
    divider = Color(0x28FFFFFF),
    bubble = Color(0xFF36A65E),
    bubbleInk = Color(0xFF111111),
    bubbleTag = Color(0xFFE4FFEF),
    bubbleTagBackground = Color(0x2E000000),
    primary = Color(0xFF07B660),
    highlight = Color(0xFF08B368),
    link = Color(0xFF68D8A1),
    chipBackground = Color(0xFF214833),
    avatarBackground = Color(0xFFF7CD77),
    menuBackground = Color(0xFF414141),
    menuInk = Color(0xFFFFFFFF),
    danger = Color(0xFFE84444),
)

/** 当前主题的配色 token，默认值为浅色主题。 */
val LocalTimelineColors = staticCompositionLocalOf { LightTimelineColors }

/**
 * 跟随系统深浅色提供 MaterialTheme 与 [LocalTimelineColors]。
 *
 * @param darkTheme 是否使用深色配色，默认跟随系统设置。
 * @param content 主题作用域内的内容插槽。
 */
@Composable
fun LazyNotesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkTimelineColors else LightTimelineColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = colors.primary,
            background = colors.background,
            surface = colors.surface,
            onBackground = colors.ink,
            onSurface = colors.ink,
            onSurfaceVariant = colors.muted,
            error = colors.danger,
        )
    } else {
        lightColorScheme(
            primary = colors.primary,
            background = colors.background,
            surface = colors.surface,
            onBackground = colors.ink,
            onSurface = colors.ink,
            onSurfaceVariant = colors.muted,
            error = colors.danger,
        )
    }
    CompositionLocalProvider(LocalTimelineColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * 组件预览通用画布，填充应用背景色以便检查浅/深色对比。
 *
 * @param content 预览内容插槽。
 */
@Composable
internal fun ComponentPreviewSurface(content: @Composable () -> Unit) {
    Surface(color = LocalTimelineColors.current.background) {
        content()
    }
}
