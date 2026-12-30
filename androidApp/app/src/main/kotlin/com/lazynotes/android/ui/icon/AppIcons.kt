package com.lazynotes.android.ui.icon

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.lazynotes.android.ui.theme.LazyNotesTheme
import com.lazynotes.android.ui.theme.LocalTimelineColors

/**
 * 返回箭头图标。
 *
 * @param color 描边颜色。
 * @param modifier 外部布局修饰符，默认尺寸 20dp。
 */
@Composable
internal fun BackArrowIcon(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(size.width * 0.65f, size.height * 0.18f)
            lineTo(size.width * 0.30f, size.height * 0.50f)
            lineTo(size.width * 0.65f, size.height * 0.82f)
        }
        drawPath(path, color = color, style = stroke)
    }
}

/**
 * 搜索放大镜图标。
 *
 * @param color 描边颜色。
 * @param modifier 外部布局修饰符，默认尺寸 20dp。
 */
@Composable
internal fun SearchIcon(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val radius = size.minDimension * 0.31f
        val center = Offset(size.width * 0.44f, size.height * 0.44f)
        drawCircle(color = color, radius = radius, center = center, style = stroke)
        drawLine(
            color = color,
            start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
            end = Offset(size.width * 0.86f, size.height * 0.86f),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * 顶栏更多（三点）图标。
 *
 * @param color 圆点填充色。
 * @param modifier 外部布局修饰符，默认尺寸 20dp。
 */
@Composable
internal fun MoreIcon(color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val r = 1.8.dp.toPx()
        val cy = size.height / 2f
        drawCircle(color, r, Offset(size.width * 0.22f, cy))
        drawCircle(color, r, Offset(size.width * 0.50f, cy))
        drawCircle(color, r, Offset(size.width * 0.78f, cy))
    }
}

/**
 * 标签图标。
 *
 * @param color 描边与孔位填充色。
 * @param modifier 外部布局修饰符，默认尺寸 18dp。
 */
@Composable
internal fun TagIcon(color: Color, modifier: Modifier = Modifier.size(18.dp)) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(size.width * 0.15f, size.height * 0.48f)
            lineTo(size.width * 0.15f, size.height * 0.15f)
            lineTo(size.width * 0.48f, size.height * 0.15f)
            lineTo(size.width * 0.87f, size.height * 0.54f)
            lineTo(size.width * 0.54f, size.height * 0.87f)
            close()
        }
        drawPath(path, color = color, style = stroke)
        drawCircle(
            color,
            radius = 1.5.dp.toPx(),
            center = Offset(size.width * 0.34f, size.height * 0.34f)
        )
    }
}

/**
 * 列表行右侧进入箭头图标。
 *
 * @param color 描边颜色。
 * @param modifier 外部布局修饰符，默认尺寸 16dp。
 */
@Composable
internal fun ChevronRightIcon(color: Color, modifier: Modifier = Modifier.size(16.dp)) {
    Canvas(modifier) {
        val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(size.width * 0.34f, size.height * 0.20f)
            lineTo(size.width * 0.68f, size.height * 0.50f)
            lineTo(size.width * 0.34f, size.height * 0.80f)
        }
        drawPath(path, color = color, style = stroke)
    }
}

@Preview(name = "通用图标 · 浅色", showBackground = true)
@Preview(name = "通用图标 · 深色", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun AppIconsPreview() {
    LazyNotesTheme {
        val colors = LocalTimelineColors.current
        Surface(color = colors.surface) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackArrowIcon(color = colors.ink)
                SearchIcon(color = colors.ink)
                MoreIcon(color = colors.ink)
                TagIcon(color = colors.ink)
                ChevronRightIcon(color = colors.muted)
            }
        }
    }
}
