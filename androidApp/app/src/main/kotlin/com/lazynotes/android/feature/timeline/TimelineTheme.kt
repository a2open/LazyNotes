package com.lazynotes.android.feature.timeline

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** 时间线页面配色 token，与原型 LazyNotes.html 的浅色/深色主题保持一致。 */
@Immutable
data class TimelineColors(
    val background: Color,
    val bar: Color,
    val surface: Color,
    val ink: Color,
    val muted: Color,
    val divider: Color,
    val bubble: Color,
    val bubbleInk: Color,
    val primary: Color,
    val highlight: Color,
    val avatarBackground: Color,
    val menuBackground: Color,
    val menuInk: Color,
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
    primary = Color(0xFF07B660),
    highlight = Color(0xFF08B368),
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
    primary = Color(0xFF07B660),
    highlight = Color(0xFF08B368),
    avatarBackground = Color(0xFFF7CD77),
    menuBackground = Color(0xFF414141),
    menuInk = Color(0xFFFFFFFF),
    danger = Color(0xFFE84444),
)

val LocalTimelineColors = staticCompositionLocalOf { LightTimelineColors }

/** 跟随系统深浅色提供 MaterialTheme 与 [LocalTimelineColors]。 */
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
