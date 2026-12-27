package cc.vmukha.cfolio.ui.portfolio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cc.vmukha.cfolio.data.HistoryPoint

data class ChartSeries(val label: String, val color: Color, val points: List<HistoryPoint>)

/**
 * Простой линейный график на Canvas с перекрестием при касании/перетаскивании.
 * [formatValue] форматирует значение по оси Y, [formatTime] — метку времени (мс).
 */
@Composable
fun LineChart(
    series: List<ChartSeries>,
    formatValue: (Double) -> String,
    formatTime: (Long) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 220.dp,
    fill: Boolean = true,
) {
    val all = series.flatMap { it.points }
    if (all.size < 2) {
        Box(modifier.fillMaxWidth().height(height)) {
            Text("Недостаточно данных", Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        return
    }
    val tMin = all.minOf { it.timestamp }
    val tMax = all.maxOf { it.timestamp }.coerceAtLeast(tMin + 1)
    var vMin = all.minOf { it.value }
    var vMax = all.maxOf { it.value }
    if (vMax - vMin < 1e-9) { vMin -= 1; vMax += 1 }
    val pad = (vMax - vMin) * 0.08
    vMin -= pad; vMax += pad

    var touchX by remember(series) { mutableStateOf<Float?>(null) }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val cursorColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(modifier) {
        // Подпись под пальцем: время и значения всех серий.
        val readout = touchX?.let { x -> x to series.map { s -> s to nearest(s.points, x, tMin, tMax) } }
        Text(
            text = readout?.let { (_, vals) ->
                val t = vals.firstNotNullOfOrNull { it.second }?.timestamp
                (t?.let(formatTime) ?: "") + vals.mapNotNull { (s, p) ->
                    p?.let { "  ${if (series.size > 1) s.label + " " else ""}${formatValue(it.value)}" }
                }.joinToString("")
            } ?: "${formatTime(tMin)} — ${formatTime(tMax)}",
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
        )
        Canvas(
            Modifier.fillMaxWidth().height(height)
                .pointerInput(series) {
                    detectTapGestures(onPress = { touchX = it.x / size.width; tryAwaitRelease(); touchX = null })
                }
                .pointerInput(series) {
                    detectHorizontalDragGestures(
                        onDragStart = { touchX = it.x / size.width },
                        onDragEnd = { touchX = null },
                        onDragCancel = { touchX = null },
                    ) { change, _ -> touchX = (change.position.x / size.width).coerceIn(0f, 1f) }
                }
        ) {
            val w = size.width; val h = size.height
            fun x(t: Long) = ((t - tMin).toDouble() / (tMax - tMin) * w).toFloat()
            fun y(v: Double) = (h - (v - vMin) / (vMax - vMin) * h).toFloat()

            for (i in 1..3) {
                val gy = h * i / 4f
                drawLine(gridColor, Offset(0f, gy), Offset(w, gy), 1f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
            series.forEach { s ->
                val pts = s.points.sortedBy { it.timestamp }
                if (pts.size < 2) return@forEach
                val line = Path().apply {
                    moveTo(x(pts[0].timestamp), y(pts[0].value))
                    for (p in pts.drop(1)) lineTo(x(p.timestamp), y(p.value))
                }
                if (fill && series.size == 1) {
                    val area = Path().apply {
                        addPath(line); lineTo(x(pts.last().timestamp), h); lineTo(x(pts[0].timestamp), h); close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(s.color.copy(alpha = 0.25f), Color.Transparent)))
                }
                drawPath(line, s.color, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            }
            touchX?.let { fx ->
                val cx = fx * w
                drawLine(cursorColor, Offset(cx, 0f), Offset(cx, h), 1.dp.toPx())
                series.forEach { s ->
                    nearest(s.points, fx, tMin, tMax)?.let { p ->
                        drawCircle(s.color, 4.dp.toPx(), Offset(x(p.timestamp), y(p.value)))
                    }
                }
            }
        }
        Text("${formatValue(vMin + pad)} … ${formatValue(vMax - pad)}", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun nearest(points: List<HistoryPoint>, fx: Float, tMin: Long, tMax: Long): HistoryPoint? {
    if (points.isEmpty()) return null
    val t = tMin + ((tMax - tMin) * fx).toLong()
    return points.minByOrNull { kotlin.math.abs(it.timestamp - t) }
}
