package com.lazynotes.android.ui.layout

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lazynotes.android.ui.theme.ComponentPreviewSurface
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors
import com.lazynotes.shared.ViewState

/**
 * 按页面状态切换内容。
 * [ViewState.Success] 靠左上对齐，其余状态居中。
 *
 * @param onRetry 为 null 时默认失败态隐藏重试按钮。自定义 [failure] 需自行绑定重试。
 * @param empty 默认显示“暂无内容”。
 */
@Composable
internal fun StateLayout(
    state: ViewState,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
    loading: @Composable () -> Unit = { StateLoadingView() },
    failure: @Composable () -> Unit = { StateFailureView(onRetry = onRetry) },
    empty: @Composable () -> Unit = { StateEmptyView(description = "暂无内容") },
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier,
        contentAlignment = if (state == ViewState.Success) Alignment.TopStart else Alignment.Center,
    ) {
        when (state) {
            ViewState.Loading -> loading()
            ViewState.Failure -> failure()
            ViewState.Empty -> empty()
            ViewState.Success -> content()
        }
    }
}

/** 默认加载指示器，可直接复用于全页或弹层内的局部区块。 */
@Composable
internal fun StateLoadingView(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    strokeWidth: Dp = 2.5.dp,
) {
    CircularProgressIndicator(
        modifier = modifier.size(size),
        color = LocalTimelineColors.current.primary,
        strokeWidth = strokeWidth,
    )
}

/**
 * 居中展示读取失败提示。
 *
 * @param onRetry 为 null 时隐藏重试按钮。
 */
@Composable
internal fun StateFailureView(
    modifier: Modifier = Modifier,
    message: String = "加载失败，点击重试",
    retryLabel: String = "重试",
    onRetry: (() -> Unit)? = null,
) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            color = colors.danger,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        if (onRetry != null) {
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onRetry) {
                Text(
                    text = retryLabel,
                    color = colors.primary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * 空态可在说明下方提供引导操作。
 *
 * @param title 为 null 时隐藏标题。
 * @param description 为 null 时隐藏说明。
 * @param actionLabel 仅当文案与 [onAction] 均非 null 时显示按钮。
 */
@Composable
internal fun StateEmptyView(
    modifier: Modifier = Modifier,
    title: String? = null,
    description: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
) {
    val colors = LocalTimelineColors.current
    Column(
        modifier = modifier.padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            icon()
            if (title != null || description != null) {
                Spacer(Modifier.height(14.dp))
            }
        }
        if (title != null) {
            Text(
                text = title,
                color = colors.ink,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
            )
        }
        if (description != null) {
            if (title != null) Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                color = colors.muted,
                fontSize = if (title == null) 15.sp else 14.sp,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    color = colors.link,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** 已有旧数据但读取失败时的顶部重试横幅，点击触发重新加载。 */
@Composable
internal fun ReadErrorBanner(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    message: String = "加载失败，点击重试",
) {
    val colors = LocalTimelineColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .clickable(onClick = onRetry)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = message, color = colors.danger, fontSize = 13.sp)
        }
        HorizontalDivider(color = colors.divider, thickness = 0.5.dp)
    }
}

@Preview(name = "加载态 · 浅色", showBackground = true, widthDp = 390, heightDp = 260)
@Preview(
    name = "加载态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 260,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun StateLayoutLoadingPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            StateLayout(state = ViewState.Loading, modifier = Modifier.fillMaxSize()) {}
        }
    }
}

@Preview(name = "失败态 · 浅色", showBackground = true, widthDp = 390, heightDp = 260)
@Preview(
    name = "失败态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 260,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun StateLayoutFailurePreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            StateLayout(
                state = ViewState.Failure,
                modifier = Modifier.fillMaxSize(),
                onRetry = {}
            ) {}
        }
    }
}

@Preview(name = "空态 · 浅色", showBackground = true, widthDp = 390, heightDp = 260)
@Preview(
    name = "空态 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 260,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun StateLayoutEmptyPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            StateLayout(
                state = ViewState.Empty,
                modifier = Modifier.fillMaxSize(),
                empty = {
                    StateEmptyView(
                        title = "暂无内容",
                        description = "这里还没有可展示的数据。",
                        actionLabel = "刷新",
                        onAction = {},
                    )
                },
            ) {}
        }
    }
}

@Preview(name = "成功态与重试横幅 · 浅色", showBackground = true, widthDp = 390, heightDp = 260)
@Preview(
    name = "成功态与重试横幅 · 深色",
    showBackground = true,
    widthDp = 390,
    heightDp = 260,
    uiMode = Configuration.UI_MODE_NIGHT_YES
)
@Composable
private fun StateLayoutSuccessWithBannerPreview() {
    LazyNotesTheme {
        ComponentPreviewSurface {
            Column(modifier = Modifier.fillMaxSize()) {
                ReadErrorBanner(onRetry = {})
                StateLayout(
                    state = ViewState.Success,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    Text(
                        text = "正常内容区域",
                        color = LocalTimelineColors.current.ink,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}
