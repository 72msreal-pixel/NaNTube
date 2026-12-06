package com.nan.nantube.ui.time

import com.nan.nantube.language.TextKey
import com.nan.nantube.language.tr
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nan.nantube.ui.NanColors
import com.nan.nantube.ui.YtDivider
import com.nan.nantube.ui.YtText

private val CHART_STEPS = listOf(10, 20, 30, 60, 120, 180, 240, 360, 480, 720, 1440)
private val CHART_HEIGHT = 112.dp
private const val BAR_SHARE = 0.79f

@Composable
internal fun UsageChart(values: List<Long>, today: Long) {
    val colors = NanColors
    val grid = YtDivider
    val peak = values.maxOrNull() ?: 0L
    val top = CHART_STEPS.firstOrNull { it * 60_000L >= peak } ?: CHART_STEPS.last()
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp)) {
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(CHART_HEIGHT)) {
                val column = size.width / values.size
                val bar = column * BAR_SHARE
                val radius = CornerRadius(4.dp.toPx())
                listOf(0.5.dp.toPx(), size.height / 2).forEach { hLine(grid, it, 1.dp.toPx()) }
                values.forEachIndexed { index, ms ->
                    val height = (ms / (top * 60_000f)).coerceIn(0f, 1f) * size.height
                    if (height <= 0f) return@forEachIndexed
                    val left = index * column + (column - bar) / 2
                    val shape = RoundRect(left, size.height - height, left + bar, size.height, radius, radius, CornerRadius.Zero, CornerRadius.Zero)
                    drawPath(Path().apply { addRoundRect(shape) }, colors.Blue)
                }
                hLine(colors.Divider, size.height, 2.dp.toPx())
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                values.indices.forEach { index ->
                    val day = today - (values.lastIndex - index)
                    val isToday = day == today
                    Text(
                        if (isToday) tr(TextKey.Today) else weekdayText(day),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        color = if (isToday) YtText else NanColors.TextSecondary
                    )
                }
            }
        }
        Box(Modifier.width(48.dp).height(CHART_HEIGHT).padding(start = 8.dp)) {
            AxisLabel(axisText(top), Modifier.align(Alignment.TopStart).offset(y = (-8).dp))
            AxisLabel(axisText(top / 2), Modifier.align(Alignment.CenterStart))
        }
    }
}

private fun DrawScope.hLine(color: Color, y: Float, width: Float) =
    drawLine(color, Offset(0f, y), Offset(size.width, y), width)

@Composable
private fun AxisLabel(text: String, modifier: Modifier) =
    Text(text, modifier, fontSize = 11.sp, color = NanColors.TextSecondary, maxLines = 1, softWrap = false)
