package com.hustlecorex.workout.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hustlecorex.workout.ui.Hcx
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** One point on a chart. `label` is what the x axis and the tooltip call it. */
data class ChartPoint(val label: String, val value: Double)

/**
 * THE PROGRESS CHART. Touch it and it answers.
 *
 * Tap or drag anywhere across it and the nearest session is selected: a
 * crosshair drops onto the point, a tooltip says the number and the day, and
 * the caller is told which index so it can show that day's sets underneath.
 * Selection is owned by the CALLER, so a tap on a history row below the chart
 * moves the crosshair too.
 *
 * Why it draws what it draws:
 *   - Monotone cubic, not Catmull-Rom. A smoothing curve that overshoots draws
 *     a peak between two sessions that never happened, which on a data chart
 *     is a lie in a nice colour.
 *   - Y axis on "nice" ticks (1, 2, 5 x 10^n) with headroom, so 30 kg reads as
 *     30 and not 29.4, and the top point is not glued to the frame.
 *   - Only three x labels. Twelve dates across a phone are unreadable, and the
 *     tooltip already names the exact day of whatever is touched.
 *   - Drag is HORIZONTAL only, so the chart can sit inside a scrolling list
 *     without stealing the vertical scroll.
 */
@Composable
fun InteractiveLineChart(
    points: List<ChartPoint>,
    selected: Int?,
    onSelect: (Int) -> Unit,
    color: Color,
    format: (Double) -> String,
    modifier: Modifier = Modifier,
    height: Dp = 236.dp,
) {
    val measurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val latestSelect = rememberUpdatedState(onSelect)
    val latestSelected = rememberUpdatedState(selected)

    // The line draws itself in left to right whenever the series changes.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(points) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }

    val axisStyle = TextStyle(color = Hcx.Muted, fontSize = 10.sp)
    val tipValueStyle = TextStyle(color = Hcx.Foreground, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    val tipLabelStyle = TextStyle(color = Hcx.Muted, fontSize = 10.sp)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(points) {
                fun pick(x: Float) {
                    if (points.isEmpty()) return
                    val left = 8.dp.toPx()
                    val right = size.width - 46.dp.toPx()
                    val idx = if (points.size == 1) 0 else {
                        val t = ((x - left) / (right - left)).coerceIn(0f, 1f)
                        (t * (points.size - 1) + 0.5f).toInt().coerceIn(0, points.size - 1)
                    }
                    if (idx != latestSelected.value) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestSelect.value(idx)
                    }
                }
                detectTapGestures { pick(it.x) }
            }
            .pointerInput(points) {
                fun pick(x: Float) {
                    if (points.isEmpty()) return
                    val left = 8.dp.toPx()
                    val right = size.width - 46.dp.toPx()
                    val idx = if (points.size == 1) 0 else {
                        val t = ((x - left) / (right - left)).coerceIn(0f, 1f)
                        (t * (points.size - 1) + 0.5f).toInt().coerceIn(0, points.size - 1)
                    }
                    if (idx != latestSelected.value) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        latestSelect.value(idx)
                    }
                }
                detectHorizontalDragGestures(onDragStart = { pick(it.x) }) { change, _ ->
                    change.consume()
                    pick(change.position.x)
                }
            },
    ) {
        if (points.isEmpty()) return@Canvas

        val left = 8.dp.toPx()
        val right = size.width - 46.dp.toPx()
        // Room above the top gridline for the tooltip, so it never sits on the
        // highest y label.
        val top = 50.dp.toPx()
        val bottom = size.height - 24.dp.toPx()
        val plotW = right - left
        val plotH = bottom - top

        // ── Y scale on nice ticks ────────────────────────────────────────
        val lo = points.minOf { it.value }
        val hi = points.maxOf { it.value }
        val ticks = niceTicks(lo, hi, 4)
        val yMin = ticks.first()
        val yMax = ticks.last()
        val span = (yMax - yMin).takeIf { it > 0 } ?: 1.0
        fun yOf(v: Double): Float = bottom - ((v - yMin) / span).toFloat() * plotH
        fun xOf(i: Int): Float =
            if (points.size == 1) left + plotW / 2f else left + plotW * i / (points.size - 1)

        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx()))
        ticks.forEach { t ->
            val y = yOf(t)
            drawLine(Hcx.Border, Offset(left, y), Offset(right, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
            val text = measurer.measure(format(t), axisStyle)
            drawText(text, topLeft = Offset(right + 8.dp.toPx(), y - text.size.height / 2f))
        }

        // ── X labels: first, middle, last ────────────────────────────────
        val labelIdx = when {
            points.size == 1 -> listOf(0)
            points.size == 2 -> listOf(0, 1)
            else -> listOf(0, (points.size - 1) / 2, points.size - 1)
        }.distinct()
        labelIdx.forEach { i ->
            val text = measurer.measure(points[i].label, axisStyle)
            val cx = xOf(i)
            val x = (cx - text.size.width / 2f).coerceIn(0f, right - text.size.width.toFloat())
            drawText(text, topLeft = Offset(x, bottom + 7.dp.toPx()))
        }

        val xs = FloatArray(points.size) { xOf(it) }
        val ys = FloatArray(points.size) { yOf(points[it].value) }

        // ── Line and fill, revealed left to right ────────────────────────
        val line = monotonePath(xs, ys)
        clipRect(left = 0f, top = 0f, right = left + (plotW + 12.dp.toPx()) * reveal.value, bottom = size.height) {
            if (points.size > 1) {
                val fill = Path().apply {
                    addPath(line)
                    lineTo(xs.last(), bottom)
                    lineTo(xs.first(), bottom)
                    close()
                }
                drawPath(
                    fill,
                    Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = 0.30f), color.copy(alpha = 0.0f)),
                        startY = top,
                        endY = bottom,
                    ),
                )
                drawPath(
                    line,
                    color,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            // Dots only while there is room for them to mean something.
            if (points.size <= 24) {
                for (i in points.indices) {
                    drawCircle(Hcx.Surface, radius = 3.5.dp.toPx(), center = Offset(xs[i], ys[i]))
                    drawCircle(color, radius = 3.5.dp.toPx(), center = Offset(xs[i], ys[i]), style = Stroke(2.dp.toPx()))
                }
            }
        }

        // ── Selection: crosshair, dot, tooltip ───────────────────────────
        val sel = selected?.takeIf { it in points.indices } ?: return@Canvas
        val sx = xs[sel]
        val sy = ys[sel]
        drawLine(
            color.copy(alpha = 0.45f),
            Offset(sx, top - 6.dp.toPx()),
            Offset(sx, bottom),
            strokeWidth = 1.5.dp.toPx(),
        )
        drawCircle(color.copy(alpha = 0.22f), radius = 11.dp.toPx(), center = Offset(sx, sy))
        drawCircle(color, radius = 6.dp.toPx(), center = Offset(sx, sy))
        drawCircle(Hcx.Surface, radius = 2.5.dp.toPx(), center = Offset(sx, sy))

        val v = measurer.measure(format(points[sel].value), tipValueStyle)
        val l = measurer.measure(points[sel].label, tipLabelStyle)
        val padH = 9.dp.toPx()
        val padV = 5.dp.toPx()
        val w = max(v.size.width, l.size.width) + padH * 2
        val h = v.size.height + l.size.height + padV * 2
        val bx = (sx - w / 2f).coerceIn(0f, size.width - w)
        val by = 0f
        drawRoundRect(
            Hcx.SurfaceRaised,
            topLeft = Offset(bx, by),
            size = Size(w, h),
            cornerRadius = CornerRadius(8.dp.toPx()),
        )
        drawRoundRect(
            color.copy(alpha = 0.55f),
            topLeft = Offset(bx, by),
            size = Size(w, h),
            cornerRadius = CornerRadius(8.dp.toPx()),
            style = Stroke(1.dp.toPx()),
        )
        drawText(v, topLeft = Offset(bx + (w - v.size.width) / 2f, by + padV))
        drawText(l, topLeft = Offset(bx + (w - l.size.width) / 2f, by + padV + v.size.height))
    }
}

/**
 * Fritsch-Carlson monotone cubic through the points. Between two sessions the
 * curve never rises above the higher one or dips below the lower one.
 */
private fun monotonePath(xs: FloatArray, ys: FloatArray): Path {
    val n = xs.size
    val path = Path()
    if (n == 0) return path
    path.moveTo(xs[0], ys[0])
    if (n == 1) return path
    if (n == 2) {
        path.lineTo(xs[1], ys[1])
        return path
    }
    val d = FloatArray(n - 1) { i -> (ys[i + 1] - ys[i]) / (xs[i + 1] - xs[i]) }
    val m = FloatArray(n)
    m[0] = d[0]
    m[n - 1] = d[n - 2]
    for (i in 1 until n - 1) {
        m[i] = if (d[i - 1] * d[i] <= 0f) 0f else (d[i - 1] + d[i]) / 2f
    }
    for (i in 0 until n - 1) {
        if (d[i] == 0f) {
            m[i] = 0f
            m[i + 1] = 0f
            continue
        }
        val a = m[i] / d[i]
        val b = m[i + 1] / d[i]
        val s = a * a + b * b
        if (s > 9f) {
            val t = 3f / sqrt(s)
            m[i] = t * a * d[i]
            m[i + 1] = t * b * d[i]
        }
    }
    for (i in 0 until n - 1) {
        val h = (xs[i + 1] - xs[i]) / 3f
        path.cubicTo(
            xs[i] + h, ys[i] + m[i] * h,
            xs[i + 1] - h, ys[i + 1] - m[i + 1] * h,
            xs[i + 1], ys[i + 1],
        )
    }
    return path
}

/**
 * About `count` evenly spaced round numbers covering lo..hi with a little
 * headroom. A flat series gets a band around it instead of a zero-height axis.
 */
private fun niceTicks(lo: Double, hi: Double, count: Int): List<Double> {
    var min = lo
    var max = hi
    if (abs(max - min) < 1e-9) {
        val pad = max(1.0, abs(max) * 0.1)
        min -= pad
        max += pad
    } else {
        val pad = (max - min) * 0.12
        min -= pad
        max += pad
    }
    if (lo >= 0.0 && min < 0.0) min = 0.0
    val rough = (max - min) / max(1, count - 1)
    val mag = 10.0.pow(floor(log10(rough)))
    val norm = rough / mag
    val step = when {
        norm <= 1.0 -> 1.0
        norm <= 2.0 -> 2.0
        norm <= 5.0 -> 5.0
        else -> 10.0
    } * mag
    val start = floor(min / step) * step
    val end = ceil(max / step) * step
    val out = ArrayList<Double>()
    var v = start
    while (v <= end + step * 0.5 && out.size < 12) {
        out.add(v)
        v += step
    }
    return if (out.size >= 2) out else listOf(min(lo, start), max(hi, end))
}
