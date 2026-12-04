package nodomain.freeyourgadget.gadgetbridge.activities.beam

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.ui.light.DAY_AXIS
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightBarStrip
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightGroupLabel
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightHeadline
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightLineChart
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRule
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStatRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStateMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightWeekBars

private fun minutes(m: Int) = formatHm(m * 60L)

// ---------------------------------------------------------------------------------------------

/** Heart rate: resting, the day as a line, its range, time in zones, and resting over a week. */
class BeamHeartRateActivity : BeamDayActivity<HeartData.Day>() {
    override fun titleRes() = R.string.beam_heart_rate
    override fun load(day: BeamDay) = HeartData.load(device, day)

    @Composable
    override fun Content(data: HeartData.Day) {
        val context = LocalContext.current
        if (data.points.isEmpty()) {
            LightStateMessage(context.getString(R.string.beam_no_data_day))
            return
        }
        val start = dayStartOf(data.points.first().first)
        LightHeadline(
            context.getString(R.string.beam_bpm, data.resting),
            context.getString(R.string.beam_resting),
        )
        LightLineChart(
            points = data.points,
            from = start,
            to = start + 86400,
            min = 40f,
            max = (data.max + 10).coerceAtLeast(120).toFloat(),
            axisLabels = DAY_AXIS,
            guide = data.resting.toFloat(),
            yLabels = "40" to "${(data.max + 10).coerceAtLeast(120)}",
        )
        LightGroupLabel(context.getString(R.string.beam_today_range))
        LightStatRow(context.getString(R.string.beam_latest), context.getString(R.string.beam_bpm, data.latest))
        LightStatRow(context.getString(R.string.beam_average), context.getString(R.string.beam_bpm, data.avg))
        LightStatRow(context.getString(R.string.beam_lowest), context.getString(R.string.beam_bpm, data.min))
        LightStatRow(context.getString(R.string.beam_highest), context.getString(R.string.beam_bpm, data.max))

        if (data.zoneMinutes.drop(1).any { it > 0 }) {
            LightGroupLabel(context.getString(R.string.beam_time_in_zones))
            val zoneColors = listOf(
                R.color.hr_zone_warm_up_color, R.color.hr_zone_easy_color, R.color.hr_zone_aerobic_color,
                R.color.hr_zone_threshold_color, R.color.hr_zone_maximum_color,
            )
            for (z in 5 downTo 1) {
                LightStatRow(
                    context.getString(R.string.beam_zone, z),
                    minutes(data.zoneMinutes[z]),
                    note = context.getString(R.string.beam_bpm_plus, data.zoneFloors[z - 1]),
                    swatch = colorResource(zoneColors[z - 1]),
                )
            }
        }

        if (data.weekResting.any { it > 0 }) {
            LightRule(Modifier.padding(top = 16.dp))
            LightGroupLabel(context.getString(R.string.beam_resting_7_days))
            LightWeekBars(
                values = data.weekResting.map { it.toFloat() },
                letters = data.weekLetters,
                labels = data.weekResting.map { if (it > 0) "$it" else "–" },
            )
        }
    }
}

private fun dayStartOf(epoch: Long): Long {
    val c = java.util.Calendar.getInstance()
    c.timeInMillis = epoch * 1000
    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
    c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    return c.timeInMillis / 1000
}

// ---------------------------------------------------------------------------------------------

/** Body Battery: where it is now, the day's curve, charged vs drained, and a week of ranges. */
class BeamBodyEnergyActivity : BeamDayActivity<EnergyData.Day>() {
    override fun titleRes() = R.string.beam_body_battery
    override fun load(day: BeamDay) = EnergyData.load(device, day)

    @Composable
    override fun Content(data: EnergyData.Day) {
        val context = LocalContext.current
        if (data.points.isEmpty()) {
            LightStateMessage(context.getString(R.string.beam_no_data_day))
            return
        }
        val start = dayStartOf(data.points.first().first)
        LightHeadline("${data.latest}", context.getString(R.string.beam_of_100))
        LightLineChart(
            points = data.points,
            from = start,
            to = start + 86400,
            min = 0f,
            max = 100f,
            axisLabels = DAY_AXIS,
            fill = true,
            yLabels = "0" to "100",
        )
        LightGroupLabel(context.getString(R.string.beam_today_range))
        LightStatRow(context.getString(R.string.beam_highest), "${data.high}")
        LightStatRow(context.getString(R.string.beam_lowest), "${data.low}")
        LightStatRow(context.getString(R.string.beam_charged), "+${data.charged}")
        LightStatRow(context.getString(R.string.beam_drained), "−${data.drained}")

        if (data.weekRanges.any { it.second > 0 }) {
            LightRule(Modifier.padding(top = 16.dp))
            LightGroupLabel(context.getString(R.string.beam_range_7_days))
            LightWeekBars(
                values = data.weekRanges.map { it.second.toFloat() },
                letters = data.weekLetters,
                labels = data.weekRanges.map { if (it.second > 0) "${it.first}–${it.second}" else "–" },
                ranges = data.weekRanges.map { it.first.toFloat() to it.second.toFloat() },
            )
        }
    }
}

// ---------------------------------------------------------------------------------------------

/** Stress: the day's readings colored by level (the one place color carries meaning), time per level. */
class BeamStressActivity : BeamDayActivity<StressDayData.Day>() {
    override fun titleRes() = R.string.beam_stress
    override fun load(day: BeamDay) = StressDayData.load(device, day)

    @Composable
    override fun Content(data: StressDayData.Day) {
        val context = LocalContext.current
        if (data.points.isEmpty()) {
            LightStateMessage(context.getString(R.string.beam_no_data_day))
            return
        }
        val levelColors: List<Color> = listOf(
            colorResource(R.color.chart_stress_relaxed),
            colorResource(R.color.chart_stress_mild),
            colorResource(R.color.chart_stress_moderate),
            colorResource(R.color.chart_stress_high),
        )
        val levelNames = listOf(
            R.string.beam_stress_relaxed, R.string.beam_stress_mild,
            R.string.beam_stress_moderate, R.string.beam_stress_high,
        ).map { context.getString(it) }

        val start = dayStartOf(data.points.first().first)
        LightHeadline("${data.avg}", context.getString(R.string.beam_stress_avg, levelNames[data.levelOf(data.avg)]))
        LightBarStrip(
            bars = data.points.map { (t, v) -> Triple(t, v.toFloat(), levelColors[data.levelOf(v)]) },
            from = start,
            to = start + 86400,
            max = 100f,
            axisLabels = DAY_AXIS,
            barSeconds = 180,
        )
        LightGroupLabel(context.getString(R.string.beam_time_per_level))
        for (i in 3 downTo 0) {
            val lo = data.ranges[i]
            val hi = if (i < 3) data.ranges[i + 1] - 1 else 100
            LightStatRow(levelNames[i], minutes(data.levelMinutes[i]), note = "$lo–$hi", swatch = levelColors[i])
        }
        LightStatRow(context.getString(R.string.beam_highest), "${data.max}")

        if (data.weekAvg.any { it > 0 }) {
            LightRule(Modifier.padding(top = 16.dp))
            LightGroupLabel(context.getString(R.string.beam_avg_7_days))
            LightWeekBars(
                values = data.weekAvg.map { it.toFloat() },
                letters = data.weekLetters,
                labels = data.weekAvg.map { if (it > 0) "$it" else "–" },
            )
        }
    }
}
