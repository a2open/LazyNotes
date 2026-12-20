package com.lazynotes.android.feature.timeline.components

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview
import com.lazynotes.android.feature.timeline.LazyNotesTheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.lazynotes.android.feature.timeline.LocalTimelineColors

/** 长按气泡后弹出的深灰悬浮菜单（失败时将编辑替换为重试），空间不足时自动翻到气泡下方。 */
@Composable
internal fun NoteBubbleMenu(
    onCopy: () -> Unit,
    failed: Boolean,
    onEditOrRetry: (() -> Unit)?,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val topSafePx = with(density) { 96.dp.roundToPx() }
    val positionProvider = object : PopupPositionProvider {
        override fun calculatePosition(
            anchorBounds: IntRect,
            windowSize: IntSize,
            layoutDirection: LayoutDirection,
            popupContentSize: IntSize,
        ): IntOffset {
            val centeredX = anchorBounds.center.x - popupContentSize.width / 2
            val x = centeredX.coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
            val aboveY = anchorBounds.top - popupContentSize.height - gapPx
            // 气泡靠近顶栏时优先翻到气泡下方，避免被状态栏或标题栏遮挡。
            val y = if (aboveY < topSafePx) anchorBounds.bottom + gapPx else aboveY
            return IntOffset(x, y.coerceIn(marginPx, (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)))
        }
    }

    // 先收起菜单，再打开确认弹窗，避免两个弹层争抢焦点。
    fun perform(action: () -> Unit) {
        onDismiss()
        action()
    }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true, dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        MenuContent(
            failed = failed,
            onCopy = { perform(onCopy) },
            onEditOrRetry = onEditOrRetry?.let { action -> { perform(action) } },
            onDelete = { perform(onDelete) },
        )
    }
}

@Composable
private fun MenuContent(
    failed: Boolean,
    onCopy: () -> Unit,
    onEditOrRetry: (() -> Unit)?,
    onDelete: () -> Unit,
) {
    val colors = LocalTimelineColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(colors.menuBackground)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MenuAction("复制", colors.menuInk, MenuIcon.Copy) { onCopy() }
        if (onEditOrRetry == null) return@Row
        if (failed) {
            MenuAction("重试", colors.menuInk, MenuIcon.Retry) { onEditOrRetry() }
        } else {
            MenuAction("编辑", colors.menuInk, MenuIcon.Edit) { onEditOrRetry() }
        }
        MenuAction("删除", colors.menuInk, MenuIcon.Delete) { onDelete() }
    }
}

private enum class MenuIcon { Copy, Edit, Retry, Delete }

@Composable
private fun MenuAction(
    label: String,
    tint: Color,
    icon: MenuIcon,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(min = 60.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = Stroke(width = size.minDimension * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (icon) {
                MenuIcon.Copy -> {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(size.width * 0.15f, size.height * 0.25f),
                        size = Size(size.width * 0.55f, size.height * 0.62f),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                        style = stroke,
                    )
                    val back = Path().apply {
                        moveTo(size.width * 0.32f, size.height * 0.24f)
                        lineTo(size.width * 0.32f, size.height * 0.13f)
                        lineTo(size.width * 0.85f, size.height * 0.13f)
                        lineTo(size.width * 0.85f, size.height * 0.72f)
                        lineTo(size.width * 0.71f, size.height * 0.72f)
                    }
                    drawPath(back, color = tint, style = stroke)
                }
                MenuIcon.Retry -> drawRetryArrow(tint)
                MenuIcon.Edit -> {
                    val pencil = Path().apply {
                        moveTo(size.width * 0.11f, size.height * 0.89f)
                        lineTo(size.width * 0.18f, size.height * 0.59f)
                        lineTo(size.width * 0.66f, size.height * 0.11f)
                        lineTo(size.width * 0.89f, size.height * 0.34f)
                        lineTo(size.width * 0.41f, size.height * 0.82f)
                        close()
                    }
                    drawPath(pencil, color = tint, style = stroke)
                }
                MenuIcon.Delete -> {
                    drawLine(tint, Offset(size.width * 0.16f, size.height * 0.26f), Offset(size.width * 0.84f, size.height * 0.26f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(size.width * 0.38f, size.height * 0.14f), Offset(size.width * 0.62f, size.height * 0.14f), stroke.width, StrokeCap.Round)
                    val bin = Path().apply {
                        moveTo(size.width * 0.26f, size.height * 0.26f)
                        lineTo(size.width * 0.32f, size.height * 0.86f)
                        lineTo(size.width * 0.68f, size.height * 0.86f)
                        lineTo(size.width * 0.74f, size.height * 0.26f)
                    }
                    drawPath(bin, color = tint, style = stroke)
                }
            }
        }
        Text(text = label, color = tint, fontSize = 12.sp, maxLines = 1)
    }
}

/** 气泡按钮与长按菜单共用的顺时针重试箭头。 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRetryArrow(tint: Color) {
    val d = size.minDimension
    val stroke = Stroke(d * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawArc(tint, 0f, 315f, false, Offset(d * 0.13f, d * 0.13f), Size(d * 0.74f, d * 0.74f), style = stroke)
    val head = Path().apply {
        moveTo(d * 0.51f, d * 0.24f)
        lineTo(d * 0.76f, d * 0.24f)
        lineTo(d * 0.76f, d * 0.05f)
    }
    drawPath(head, tint, style = stroke)
}

// 直接预览菜单内容，避免 Popup 独立窗口超出预览画布。
@Preview(name = "失败菜单与只读菜单 · 浅色", showBackground = true)
@Preview(name = "失败菜单与只读菜单 · 深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NoteBubbleMenuPreview() {
    LazyNotesTheme {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MenuContent(failed = true, onCopy = {}, onEditOrRetry = {}, onDelete = {})
            MenuContent(failed = true, onCopy = {}, onEditOrRetry = null, onDelete = {})
        }
    }
}
