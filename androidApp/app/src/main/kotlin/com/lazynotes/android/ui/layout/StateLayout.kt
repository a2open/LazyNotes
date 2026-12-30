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
 * 通用多状态布局容器：统一协调加载、失败、空态与正常内容的切换。
 *
 * [ViewState.Success] 按左上对齐交由业务内容自行排布，其余状态在容器内居中展示；
 * 调用方通过 [modifier] 决定容器铺满剩余空间或按内容高度包裹。
 *
 * @param state 当前展示状态。
 * @param modifier 外部布局修饰符，控制容器尺寸与对齐空间。
 * @param onRetry 默认失败态的重试回调，为空时隐藏重试按钮。
 * @param loading 加载态插槽，默认使用 [StateLoadingView]。
 * @param failure 失败态插槽，默认使用 [StateFailureView]。
 * @param empty 空态插槽，默认使用带“暂无内容”文案的 [StateEmptyView]。
 * @param content 成功态内容插槽。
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

/**
 * 默认加载指示器，可直接复用于全页或弹层内的局部区块。
 *
 * @param modifier 外部布局修饰符。
 * @param size 指示器直径。
 * @param strokeWidth 圆环线宽。
 */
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
 * 默认失败态视图：居中展示错误提示，提供 [onRetry] 时显示重试按钮。
 *
 * @param modifier 外部布局修饰符。
 * @param message 错误提示文案。
 * @param retryLabel 重试按钮文案。
 * @param onRetry 重试回调；为空时隐藏重试按钮。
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
 * 默认空态视图：支持可选图标、标题、辅助说明及底部引导操作。
 *
 * @param modifier 外部布局修饰符。
 * @param title 主标题文案，为空时不渲染。
 * @param description 辅助说明文案，为空时不渲染。
 * @param actionLabel 底部引导按钮文案；需与 [onAction] 同时非空才显示按钮。
 * @param onAction 底部引导按钮回调。
 * @param icon 顶部可选图标插槽。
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

/**
 * 已有旧数据但读取失败时的顶部重试横幅，点击触发重新加载。
 *
 * @param onRetry 点击横幅时的重试回调。
 * @param modifier 外部布局修饰符。
 * @param message 横幅提示文案。
 */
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
