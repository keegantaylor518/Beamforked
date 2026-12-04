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
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFigures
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
    zeroBased: Boolean = true,
) {
    BeamFill {
        LightWeekBars(values, letters, labels, Modifier.weight(1f), ranges = ranges, height = FILL, zeroBased = zeroBased)
    }
}

private fun whole(v: Float) = Math.round(v).toString()

// ---------------------------------------------------------------------------------------------

/** Heart rate. Day: latest, the day as a line, and time in zones. Week: resting by day. */
class BeamHeartRateActivity : BeamDayActivity<HeartData.Day>() {
    override fun titleRes() = R.string.beam_heart_rate
    override fun load(day: BeamDay) = HeartData.load(device, day)

    @Composable
    override fun ColumnScope.Content(data: HeartData.Day, view: Int) {
        val context = LocalContext.current
        when (view) {
            0 -> {
                if (data.points.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_day))
                val start = dayStartOf(data.points.first().first)
                val top = (data.max + 10).coerceAtLeast(120)
                BeamHero(
                    "${data.latest}",
                    context.getString(R.string.beam_unit_bpm),
                    context.getString(R.string.beam_latest_at, clockTime(context, java.util.Date(data.points.last().first * 1000))),
                )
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
                    )
                }
                BeamFigures(
                    listOf(
                        context.getString(R.string.beam_stat_resting, data.resting),
                        context.getString(R.string.beam_stat_avg, data.avg),
                        context.getString(R.string.beam_stat_low, data.min),
                        context.getString(R.string.beam_stat_high, data.max),
                    ) + listOfNotNull(
                        data.zoneMinutes.drop(1).sum().takeIf { it > 0 }
                            ?.let { context.getString(R.string.beam_stat_in_zones, formatClock(it * 60L)) },
                    ),
                )
            }
            else -> {
                val days = data.weekResting.filter { it > 0 }
                if (days.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_week))
                BeamHero(whole(days.average().toFloat()), context.getString(R.string.beam_unit_resting_bpm), context.getString(R.string.beam_avg_7_days))
                // Resting HR moves a few beats a week: bars start just under the lowest day.
                WeekFill(data.weekResting.map { it.toFloat() }, data.weekLetters, data.weekResting.map { if (it > 0) "$it" else "–" }, zeroBased = false)
                BeamFigures(weekFigures(context, days.map { it.toFloat() }, ::whole))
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
            BeamFigures(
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
            BeamHero(whole(days.map { it.second }.average().toFloat()), context.getString(R.string.beam_unit_avg_high), context.getString(R.string.beam_avg_7_days))
            WeekFill(
                data.weekRanges.map { it.second.toFloat() },
                data.weekLetters,
                data.weekRanges.map { if (it.second > 0) "${it.first}–${it.second}" else "–" },
                data.weekRanges.map { it.first.toFloat() to it.second.toFloat() },
            )
            BeamFigures(
                weekFigures(
                    context, days.map { it.second.toFloat() }, ::whole,
                    low = days.minOf { it.first }.toFloat(),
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
            BeamFigures(
                (3 downTo 0).filter { data.levelMinutes[it] > 0 }
                    .map { "${formatClock(data.levelMinutes[it] * 60L)} ${levelNames[it].lowercase()}" } +
                    context.getString(R.string.beam_stat_peak, data.max),
            )
        } else {
            val days = data.weekAvg.filter { it > 0 }
            if (days.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_week))
            BeamHero(whole(days.average().toFloat()), context.getString(R.string.beam_unit_avg), context.getString(R.string.beam_avg_7_days))
            WeekFill(data.weekAvg.map { it.toFloat() }, data.weekLetters, data.weekAvg.map { if (it > 0) "$it" else "–" })
            BeamFigures(weekFigures(context, days.map { it.toFloat() }, ::whole))
        }
    }
}
