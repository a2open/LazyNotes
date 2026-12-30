package com.lazynotes.android.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

private val DefaultAvatarInk = Color(0xFF4F3B1F)
private const val AVATAR_INSET_RATIO = 0.165f

/**
 * 统一用户方形圆角头像组件，适用于首页顶栏、笔记气泡与个人主页。
 *
 * @param modifier 外部布局修饰符。
 * @param avatarPath 头像来源（远端 HTTPS 链接或本地临时文件路径）；为空、不可达或解码失败时自动回退默认人像占位图。
 * @param size 头像正方形边长，默认 `39.dp`（与笔记气泡行对齐）。
 * @param cornerRadius 圆角半径，默认 `6.dp`。
 * @param contentDescription 无障碍朗读描述；为空时不额外声明语义。
 */
@Composable
internal fun UserAvatar(
    modifier: Modifier = Modifier,
    avatarPath: String? = null,
    size: Dp = 39.dp,
    cornerRadius: Dp = 6.dp,
    contentDescription: String? = null,
) {
    val backgroundColor = LocalTimelineColors.current.avatarBackground
    val fallbackPainter = remember(backgroundColor) { DefaultAvatarPainter(backgroundColor) }
    val sizePx = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }

    AppImage(
        source = avatarPath,
        contentDescription = contentDescription,
        targetSizePx = IntSize(sizePx, sizePx),
        placeholder = fallbackPainter,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius)),
    )
}

/**
 * 轻量矢量占位绘制器：直接接入 [AppImage] 的占位/失败/空路径槽位，
 * 避免额外容器嵌套与透明 PNG 叠加透底，同时按绘制尺寸缓存剪影路径。
 */
private class DefaultAvatarPainter(
    private val backgroundColor: Color,
) : Painter() {
    private var cachedSize: Size = Size.Unspecified
    private val bodyPath = Path()

    override val intrinsicSize: Size = Size.Unspecified

    override fun DrawScope.onDraw() {
        drawRect(color = backgroundColor)
        val insetX = size.width * AVATAR_INSET_RATIO
        val insetY = size.height * AVATAR_INSET_RATIO
        val innerWidth = size.width - insetX * 2f
        val innerHeight = size.height - insetY * 2f
        if (innerWidth <= 0f || innerHeight <= 0f) return

        if (cachedSize != size) {
            cachedSize = size
            bodyPath.reset()
            bodyPath.moveTo(insetX + innerWidth * 0.16f, insetY + innerHeight * 0.88f)
            bodyPath.quadraticTo(
                insetX + innerWidth * 0.16f,
                insetY + innerHeight * 0.58f,
                insetX + innerWidth * 0.5f,
                insetY + innerHeight * 0.58f,
            )
            bodyPath.quadraticTo(
                insetX + innerWidth * 0.84f,
                insetY + innerHeight * 0.58f,
                insetX + innerWidth * 0.84f,
                insetY + innerHeight * 0.88f,
            )
            bodyPath.close()
        }

        drawCircle(
            color = DefaultAvatarInk,
            radius = minOf(innerWidth, innerHeight) * 0.19f,
            center = Offset(
                insetX + innerWidth * 0.5f,
                insetY + innerHeight * 0.34f,
            ),
        )
        drawPath(bodyPath, color = DefaultAvatarInk)
    }
}

@Preview(name = "用户头像尺寸 · 浅色", showBackground = true)
@Preview(
    name = "用户头像尺寸 · 深色",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun UserAvatarPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                UserAvatar(size = 32.dp, cornerRadius = 6.dp)
                UserAvatar(size = 39.dp, cornerRadius = 6.dp)
                UserAvatar(size = 52.dp, cornerRadius = 8.dp)
            }
        }
    }
}
