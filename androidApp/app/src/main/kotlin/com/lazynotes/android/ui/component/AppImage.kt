package com.lazynotes.android.ui.component

import android.content.res.Configuration
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import java.io.File

/**
 * 用 Coil 加载网络或本地图片。
 *
 * @param source HTTP(S) 地址或本地文件路径。
 * @param contentDescription 为 null 时按装饰图处理。
 * @param targetSizePx 宽高都为正时按指定像素尺寸解码，否则按布局约束采样。
 * @param error 加载或解码失败时默认复用 [placeholder]。
 * @param fallback [source] 为 null、空串或纯空白时默认复用 [placeholder]。
 */
@Composable
internal fun AppImage(
    source: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    targetSizePx: IntSize? = null,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: Painter? = null,
    error: Painter? = placeholder,
    fallback: Painter? = placeholder,
) {
    val normalizedSource = source?.trim()?.takeIf { it.isNotEmpty() }
    val context = LocalContext.current
    val model = remember(context, normalizedSource, targetSizePx) {
        normalizedSource?.let { raw ->
            val data: Any = if (isRemoteImageUrl(raw)) raw else File(raw)
            val validSize = targetSizePx?.takeIf { it.width > 0 && it.height > 0 }
            ImageRequest.Builder(context)
                .data(data)
                .apply {
                    if (validSize != null) {
                        size(validSize.width, validSize.height)
                    }
                }
                .build()
        }
    }

    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        modifier = modifier,
        placeholder = placeholder,
        error = error,
        fallback = fallback,
        contentScale = contentScale,
    )
}

private fun isRemoteImageUrl(source: String): Boolean =
    source.startsWith("https://", ignoreCase = true) || source.startsWith(
        "http://",
        ignoreCase = true
    )

@Preview(name = "通用图片占位 · 浅色", showBackground = true)
@Preview(
    name = "通用图片占位 · 深色",
    showBackground = true,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun AppImageFallbackPreview() {
    LazyNotesTheme {
        val placeholderColor = LocalTimelineColors.current.avatarBackground
        val fallback = remember(placeholderColor) { ColorPainter(placeholderColor) }
        ComponentPreviewSurface {
            AppImage(
                source = null,
                contentDescription = "示例图片",
                placeholder = fallback,
                modifier = Modifier
                    .padding(16.dp)
                    .size(56.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}
