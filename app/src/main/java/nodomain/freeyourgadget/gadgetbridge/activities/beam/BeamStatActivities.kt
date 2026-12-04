package nodomain.freeyourgadget.gadgetbridge.activities.beam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFill
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamHero
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamStatGrid
import nodomain.freeyourgadget.gadgetbridge.ui.light.DAY_AXIS
import nodomain.freeyourgadget.gadgetbridge.ui.light.FILL
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightBarStrip
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightLineChart
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightThemeTokens
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightWeekBars
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightGridUnitsAsDp

/*
 * The day screens share one layout (see BeamDayActivity): hero, a graphic that stretches to fill
 * the middle, then figures two to a line, number first. All monochrome: levels read by height.
 */

private fun dayStartOf(epoch: Long): Long {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = epoch * 1000
    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
    c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    return c.timeInMillis / 1000
}

/** Seven days as bars filling the middle of the screen. */
@Composable
private fun ColumnScope.WeekFill(
    values: List<Float>,
    letters: List<String>,
    labels: List<String>,
    ranges: List<Pair<Float, Float>>? = null,
) {
    BeamFill {
        LightWeekBars(values, letters, labels, Modifier.weight(1f), ranges = ranges, height = FILL)
    }
}

// ---------------------------------------------------------------------------------------------

/** Heart rate. Day: resting, the day as a line. Zones: minutes per zone. Week: resting by day. */
class BeamHeartRateActivity : BeamDayActivity<HeartData.Day>() {
    override fun titleRes() = R.string.beam_heart_rate
    override fun load(day: BeamDay) = HeartData.load(device, day)
    override fun views() = listOf(R.string.beam_view_day, R.string.beam_view_zones, R.string.beam_view_week)

    @Composable
    override fun ColumnScope.Content(data: HeartData.Day, view: Int) {
        val context = LocalContext.current
        when (view) {
            0 -> {
                if (data.points.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_day))
                val start = dayStartOf(data.points.first().first)
                val top = (data.max + 10).coerceAtLeast(120)
                BeamHero("${data.resting}", context.getString(R.string.beam_unit_resting_bpm), context.getString(R.string.beam_range_bpm, data.min, data.max))
                BeamFill {
                    LightLineChart(
                        points = data.points,
                        from = start,
                        to = start + 86400,
                        min = 40f,
                        max = top.toFloat(),
                        axisLabels = DAY_AXIS,
                        modifier = Modifier.weight(1f),
                        height = FILL,
                        guide = data.resting.toFloat(),
                        yLabels = "40" to "$top",
                    )
                }
                BeamStatGrid(
                    listOf(
                        context.getString(R.string.beam_stat_latest, data.latest),
                        context.getString(R.string.beam_stat_avg, data.avg),
                        context.getString(R.string.beam_stat_low, data.min),
                        context.getString(R.string.beam_stat_high, data.max),
                    ),
                )
            }
            1 -> {
                val minutes = data.zoneMinutes.drop(1)
                if (minutes.none { it > 0 }) return BeamMessage(context.getString(R.string.beam_no_zones))
                BeamHero("${minutes.sum()}", context.getString(R.string.beam_unit_min_in_zones), context.getString(R.string.beam_zones_from, data.zoneFloors[0]))
                BeamFill { ZoneBars(minutes, data.zoneFloors) }
            }
            else -> {
                val days = data.weekResting.filter { it > 0 }
                if (days.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_week))
                BeamHero("${days.average().toInt()}", context.getString(R.string.beam_unit_resting_bpm), context.getString(R.string.beam_avg_7_days))
                WeekFill(data.weekResting.map { it.toFloat() }, data.weekLetters, data.weekResting.map { if (it > 0) "$it" else "–" })
                BeamStatGrid(listOf(context.getString(R.string.beam_stat_low, days.min()), context.getString(R.string.beam_stat_high, days.max())))
            }
        }
    }
}

/** Zones 5 to 1, top down: name, a bar as long as the time spent, and the minutes. */
@Composable
private fun ColumnScope.ZoneBars(minutes: List<Int>, floors: IntArray) {
    val content = LightThemeTokens.colors.content
    val most = minutes.max().coerceAtLeast(1)
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = beamInset())) {
        for (z in 5 downTo 1) {
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(5f.lightGridUnitsAsDp())) {
                    LightText("Z$z", LightTextVariant.Caps)
                    LightText("${floors[z - 1]}+", LightTextVariant.Caps, secondary = true)
                }
                Canvas(Modifier.weight(1f).fillMaxHeight(0.45f)) {
                    val w = minutes[z - 1].toFloat() / most * size.width
                    if (w > 0f) drawRect(content, Offset.Zero, Size(w.coerceAtLeast(3f), size.height))
                }
                Box(Modifier.width(4f.lightGridUnitsAsDp()), contentAlignment = Alignment.CenterEnd) {
                    LightText(formatClock(minutes[z - 1] * 60L), LightTextVariant.Fine, textAlign = TextAlign.End)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------

/** Body Battery. Day: where it is now and the day's curve. Week: each day's low to high. */
class BeamBodyEnergyActivity : BeamDayActivity<EnergyData.Day>() {
    override fun titleRes() = R.string.beam_body_battery
    override fun load(day: BeamDay) = EnergyData.load(device, day)

    @Composable
    override fun ColumnScope.Content(data: EnergyData.Day, view: Int) {
        val context = LocalContext.current
        if (view == 0) {
            if (data.points.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_day))
            val start = dayStartOf(data.points.first().first)
            BeamHero("${data.latest}", context.getString(R.string.beam_unit_of_100), context.getString(R.string.beam_latest_reading))
            BeamFill {
                LightLineChart(
                    points = data.points,
                    from = start,
                    to = start + 86400,
                    min = 0f,
                    max = 100f,
                    axisLabels = DAY_AXIS,
                    modifier = Modifier.weight(1f),
                    height = FILL,
                    fill = true,
                    yLabels = "0" to "100",
                )
            }
            BeamStatGrid(
                listOf(
                    context.getString(R.string.beam_stat_high, data.high),
                    context.getString(R.string.beam_stat_low, data.low),
                    context.getString(R.string.beam_stat_charged, data.charged),
                    context.getString(R.string.beam_stat_drained, data.drained),
                ),
            )
        } else {
            val days = data.weekRanges.filter { it.second > 0 }
            if (days.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_week))
            BeamHero("${days.map { it.second }.average().toInt()}", context.getString(R.string.beam_unit_avg_high), context.getString(R.string.beam_avg_7_days))
            WeekFill(
                data.weekRanges.map { it.second.toFloat() },
                data.weekLetters,
                data.weekRanges.map { if (it.second > 0) "${it.first}–${it.second}" else "–" },
                data.weekRanges.map { it.first.toFloat() to it.second.toFloat() },
            )
            BeamStatGrid(
                listOf(
                    context.getString(R.string.beam_stat_low, days.minOf { it.first }),
                    context.getString(R.string.beam_stat_high, days.maxOf { it.second }),
                ),
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------

/** Stress. Day: the average and every reading as a bar, its height the level. Week: averages. */
class BeamStressActivity : BeamDayActivity<StressDayData.Day>() {
    override fun titleRes() = R.string.beam_stress
    override fun load(day: BeamDay) = StressDayData.load(device, day)

    @Composable
    override fun ColumnScope.Content(data: StressDayData.Day, view: Int) {
        val context = LocalContext.current
        val levelNames = listOf(
            R.string.beam_stress_relaxed, R.string.beam_stress_mild,
            R.string.beam_stress_moderate, R.string.beam_stress_high,
        ).map { context.getString(it) }
        if (view == 0) {
            if (data.points.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_day))
            val content = LightThemeTokens.colors.content
            val start = dayStartOf(data.points.first().first)
            BeamHero("${data.avg}", context.getString(R.string.beam_unit_avg), levelNames[data.levelOf(data.avg)])
            BeamFill {
                LightBarStrip(
                    bars = data.points.map { (t, v) -> Triple(t, v.toFloat(), content) },
                    from = start,
                    to = start + 86400,
                    max = 100f,
                    axisLabels = DAY_AXIS,
                    barSeconds = 180,
                    modifier = Modifier.weight(1f),
                    height = FILL,
                )
            }
            BeamStatGrid(
                (3 downTo 0).map { "${formatClock(data.levelMinutes[it] * 60L)} ${levelNames[it].lowercase()}" } +
                    context.getString(R.string.beam_stat_peak, data.max),
            )
        } else {
            val days = data.weekAvg.filter { it > 0 }
            if (days.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_week))
            BeamHero("${days.average().toInt()}", context.getString(R.string.beam_unit_avg), context.getString(R.string.beam_avg_7_days))
            WeekFill(data.weekAvg.map { it.toFloat() }, data.weekLetters, data.weekAvg.map { if (it > 0) "$it" else "–" })
            BeamStatGrid(listOf(context.getString(R.string.beam_stat_low, days.min()), context.getString(R.string.beam_stat_high, days.max())))
        }
    }
}
