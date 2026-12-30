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
 * 通用图片展示组件，统一收口 Coil 网络/本地加载、按尺寸降采样、共享缓存与占位回退。
 *
 * @param source 图片来源（`https://` / `http://` 远程地址或本地文件路径）；为空或空白时直接展示 [fallback]。
 * @param contentDescription 无障碍朗读描述；为空时不额外声明语义。
 * @param modifier 外部布局修饰符。
 * @param targetSizePx 目标解码像素尺寸；传入有效宽高时按该尺寸降采样并加快列表复用时的内存缓存命中，为空时按布局约束自动采样。
 * @param contentScale 图片缩放裁切模式，默认 [ContentScale.Crop]。
 * @param placeholder 加载中占位绘制器；默认为空。
 * @param error 加载或解码失败时的占位绘制器；默认复用 [placeholder]。
 * @param fallback [source] 为空或空白时的占位绘制器；默认复用 [placeholder]。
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
