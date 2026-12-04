package nodomain.freeyourgadget.gadgetbridge.ui.light

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Pass as a chart's height to have it take the rest of a [BeamFill]. */
val FILL: Dp = Dp.Unspecified

private fun Modifier.chartHeight(height: Dp) = if (height == Dp.Unspecified) fillMaxHeight() else height(height)

/**
 * Beam's chart primitives, drawn directly so they follow the Light rules: white data on black,
 * gray scaffolding, labels in Light type, color only when the caller passes one in.
 */

/** A value across a time span; gaps longer than [maxGap] seconds break the line. */
@Composable
fun LightLineChart(
    points: List<Pair<Long, Float>>,
    from: Long,
    to: Long,
    min: Float,
    max: Float,
    axisLabels: List<String>,
    modifier: Modifier = Modifier,
    height: Dp = BeamSizes.chart,
    fill: Boolean = false,
    maxGap: Long = 30 * 60,
    guide: Float? = null,
    yLabels: Pair<String, String>? = null,
    yLabelWidth: Dp = 36.dp,
) {
    val content = LightThemeTokens.colors.content
    val rule = LightThemeTokens.colors.contentSecondary.copy(alpha = 0.3f)
    val fills = height == Dp.Unspecified
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset())) {
        Row(if (fills) Modifier.weight(1f) else Modifier, verticalAlignment = Alignment.Top) {
            Canvas(Modifier.weight(1f).chartHeight(height)) {
                val span = (to - from).coerceAtLeast(1).toFloat()
                val range = (max - min).takeIf { it > 0f } ?: 1f
                fun x(t: Long) = (t - from) / span * size.width
                fun y(v: Float) = size.height - (v - min).coerceIn(0f, range) / range * size.height
                drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1f)
                guide?.let {
                    drawLine(
                        rule.copy(alpha = 0.7f), Offset(0f, y(it)), Offset(size.width, y(it)), 1.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)),
                    )
                }
                if (points.isEmpty()) return@Canvas
                val runs = ArrayList<MutableList<Pair<Long, Float>>>()
                var last: Long? = null
                for (p in points) {
                    if (last == null || p.first - last > maxGap) runs.add(ArrayList())
                    runs.last().add(p)
                    last = p.first
                }
                for (run in runs) {
                    val line = Path()
                    run.forEachIndexed { i, (t, v) ->
                        if (i == 0) line.moveTo(x(t), y(v)) else line.lineTo(x(t), y(v))
                    }
                    if (fill && run.size > 1) {
                        val area = Path().apply {
                            addPath(line)
                            lineTo(x(run.last().first), size.height)
                            lineTo(x(run.first().first), size.height)
                            close()
                        }
                        drawPath(area, content.copy(alpha = 0.18f))
                    }
                    if (run.size == 1) {
                        drawCircle(content, 2.5f, Offset(x(run[0].first), y(run[0].second)))
                    } else {
                        drawPath(line, content, style = Stroke(width = 4f))
                    }
                }
            }
            if (yLabels != null) {
                Column(Modifier.width(yLabelWidth).chartHeight(height).padding(start = 6.dp)) {
                    LightText(yLabels.second, LightTextVariant.Detail, secondary = true)
                    Spacer(Modifier.weight(1f))
                    LightText(yLabels.first, LightTextVariant.Detail, secondary = true)
                }
            }
        }
        AxisLabels(axisLabels, if (yLabels != null) yLabelWidth else 0.dp)
    }
}

/** Colored bars standing on a baseline, one per sample: e.g. stress, colored by level. */
@Composable
fun LightBarStrip(
    bars: List<Triple<Long, Float, Color>>,
    from: Long,
    to: Long,
    max: Float,
    axisLabels: List<String>,
    barSeconds: Long,
    modifier: Modifier = Modifier,
    height: Dp = BeamSizes.chart,
) {
    val rule = LightThemeTokens.colors.contentSecondary.copy(alpha = 0.3f)
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset())) {
        Canvas(Modifier.fillMaxWidth().then(if (height == Dp.Unspecified) Modifier.weight(1f) else Modifier.height(height))) {
            val span = (to - from).coerceAtLeast(1).toFloat()
            drawLine(rule, Offset(0f, size.height), Offset(size.width, size.height), 1f)
            val w = (barSeconds / span * size.width).coerceAtLeast(1.5f)
            for ((t, v, c) in bars) {
                val h = (v / max).coerceIn(0f, 1f) * size.height
                drawRect(c, Offset((t - from) / span * size.width, size.height - h), Size(w, h))
            }
        }
        AxisLabels(axisLabels, 0.dp)
    }
}

/** Day-per-column bars for a week; the last (selected) day solid, the rest gray. */
@Composable
fun LightWeekBars(
    values: List<Float>,
    letters: List<String>,
    labels: List<String>,
    modifier: Modifier = Modifier,
    ranges: List<Pair<Float, Float>>? = null,
    height: Dp = BeamSizes.week,
    /** False to scale from just under the lowest value, for stats that barely move day to day. */
    zeroBased: Boolean = true,
) {
    val content = LightThemeTokens.colors.content
    val faint = LightThemeTokens.colors.contentSecondary.copy(alpha = 0.45f)
    val top = (ranges?.maxOfOrNull { it.second } ?: values.maxOrNull() ?: 1f).coerceAtLeast(1f)
    val present = values.filter { it > 0f }
    // Floor a little below the lowest day so the lowest bar is short but still there.
    val floor = if (zeroBased || present.isEmpty()) 0f
        else (present.min() - ((top - present.min()).takeIf { it > 0f } ?: (top * 0.1f)) * 0.5f).coerceAtLeast(0f)
    Column(modifier.fillMaxWidth().padding(horizontal = beamInset())) {
        Canvas(Modifier.fillMaxWidth().then(if (height == Dp.Unspecified) Modifier.weight(1f) else Modifier.height(height))) {
            val slot = size.width / values.size
            val barW = slot * 0.5f
            values.indices.forEach { i ->
                val color = if (i == values.lastIndex) content else faint
                val left = slot * i + (slot - barW) / 2
                if (ranges != null) {
                    val (lo, hi) = ranges[i]
                    if (hi <= 0f) return@forEach
                    val y0 = size.height - hi / top * size.height
                    val y1 = size.height - lo / top * size.height
                    drawRect(color, Offset(left, y0), Size(barW, (y1 - y0).coerceAtLeast(2f)))
                } else {
                    if (values[i] <= 0f) return@forEach
                    val h = ((values[i] - floor) / (top - floor).coerceAtLeast(1e-3f)).coerceIn(0.04f, 1f) * size.height
                    drawRect(color, Offset(left, size.height - h), Size(barW, h))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            letters.indices.forEach { i ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    LightText(labels[i], LightTextVariant.Fine, textAlign = TextAlign.Center, maxLines = 1)
                    LightText(letters[i].uppercase(), LightTextVariant.Caps, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun AxisLabels(labels: List<String>, endPad: Dp) {
    if (labels.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, end = endPad)) {
        labels.forEachIndexed { i, label ->
            LightText(label, LightTextVariant.Caps, secondary = true)
            if (i < labels.lastIndex) Spacer(Modifier.weight(1f))
        }
    }
}

/** 00 06 12 18 24 for a whole day. */
val DAY_AXIS = listOf("00", "06", "12", "18", "24")

/**
 * A workout's GPS route drawn on its own, no map tiles: a white line on black, scaled to fit,
 * with a ring at the start and a dot at the finish.
 */
@Composable
fun LightRouteMap(route: List<Pair<Double, Double>>, modifier: Modifier = Modifier, height: Dp = BeamSizes.route) {
    if (route.size < 2) return
    val content = LightThemeTokens.colors.content
    val midLat = Math.toRadians(route.map { it.first }.average())
    // Equirectangular projection: fine at the scale of one workout.
    val xs = route.map { it.second * kotlin.math.cos(midLat) }
    val ys = route.map { it.first }
    val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
    Canvas(modifier.fillMaxWidth().padding(horizontal = beamInset()).chartHeight(height)) {
        val pad = 10f
        val spanX = (maxX - minX).takeIf { it > 0 } ?: 1e-9
        val spanY = (maxY - minY).takeIf { it > 0 } ?: 1e-9
        val scale = minOf((size.width - 2 * pad) / spanX, (size.height - 2 * pad) / spanY)
        val offX = (size.width - spanX * scale) / 2
        val offY = (size.height - spanY * scale) / 2
        fun pt(i: Int) = Offset(
            (offX + (xs[i] - minX) * scale).toFloat(),
            (size.height - offY - (ys[i] - minY) * scale).toFloat(),
        )
        val path = Path()
        route.indices.forEach { i -> if (i == 0) path.moveTo(pt(i).x, pt(i).y) else path.lineTo(pt(i).x, pt(i).y) }
        drawPath(path, content, style = Stroke(width = 5f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawCircle(content, 9f, pt(0), style = Stroke(width = 3f))
        drawCircle(content, 7f, pt(route.lastIndex))
    }
}
