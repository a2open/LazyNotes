package com.lazynotes.android.ui.component

import android.content.res.Configuration
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 统一用户方形圆角头像组件，适用于首页顶栏、笔记气泡与个人主页。
 *
 * @param modifier 外部布局修饰符。
 * @param avatarPath 本地头像文件路径；为空、不存在或解码失败时自动回退默认人像占位图。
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
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = avatarPath) {
        value = if (avatarPath.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) { decodeLocalAvatar(avatarPath) }
        }
    }
    val shape = RoundedCornerShape(cornerRadius)
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics { this.contentDescription = contentDescription }
    } else {
        modifier
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        DefaultAvatarPlaceholder(
            size = size,
            shape = shape,
            modifier = semanticsModifier,
        )
    }
}

@Composable
private fun DefaultAvatarPlaceholder(
    size: Dp,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTimelineColors.current
    Box(modifier = modifier.size(size).clip(shape).background(colors.avatarBackground)) {
        Spacer(
            Modifier
                .matchParentSize()
                .padding(size * 0.165f)
                .drawWithCache {
                    val ink = Color(0xFF4F3B1F)
                    val body = Path().apply {
                        moveTo(this@drawWithCache.size.width * 0.16f, this@drawWithCache.size.height * 0.88f)
                        quadraticTo(
                            this@drawWithCache.size.width * 0.16f,
                            this@drawWithCache.size.height * 0.58f,
                            this@drawWithCache.size.width * 0.5f,
                            this@drawWithCache.size.height * 0.58f,
                        )
                        quadraticTo(
                            this@drawWithCache.size.width * 0.84f,
                            this@drawWithCache.size.height * 0.58f,
                            this@drawWithCache.size.width * 0.84f,
                            this@drawWithCache.size.height * 0.88f,
                        )
                        close()
                    }
                    onDrawBehind {
                        drawCircle(
                            color = ink,
                            radius = this@drawWithCache.size.minDimension * 0.19f,
                            center = Offset(
                                this@drawWithCache.size.width * 0.5f,
                                this@drawWithCache.size.height * 0.34f,
                            ),
                        )
                        drawPath(body, color = ink)
                    }
                },
        )
    }
}

private fun decodeLocalAvatar(path: String): ImageBitmap? {
    val file = File(path)
    if (!file.isFile) return null
    return runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
}

@Preview(name = "用户头像尺寸 · 浅色", showBackground = true)
@Preview(name = "用户头像尺寸 · 深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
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
