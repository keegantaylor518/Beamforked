package nodomain.freeyourgadget.gadgetbridge.activities.beam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.charts.spec.ChartTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamDetailScaffold
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightDateStepper
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightGroupLabel
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightHeadline
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRule
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStatRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamSizes
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightWeekBars
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightThemeTokens
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Beam's sleep screen: last night as a hypnogram (stages stacked by depth), the stage totals,
 * heart rate while asleep, and the last seven nights.
 */
class BeamSleepActivity : BeamDayActivity<SleepData.Screen>() {
    override fun titleRes() = R.string.menuitem_sleep

    override fun load(day: BeamDay) = SleepData.load(device, day)

    override fun dayTitle(day: BeamDay): String = if (day.isToday) getString(R.string.beam_last_night) else day.label(this)

    override fun daySubtitle(day: BeamDay, data: SleepData.Screen?): String? =
        data?.night?.takeIf { it.hasSleep }?.let { "${clock(it.start)} – ${clock(it.end)}" }

    @Composable
    override fun Content(data: SleepData.Screen) {
        SleepContent(data)
    }
}

private fun clock(date: Date?) = date?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(it) } ?: ""

fun formatHm(seconds: Long): String {
    val m = seconds / 60
    return if (m >= 60) "${m / 60}h ${"%02d".format(m % 60)}m" else "${m}m"
}

@Composable
private fun SleepContent(data: SleepData.Screen) {
    val context = LocalContext.current
    val night = data.night
    if (!night.hasSleep) {
        BeamMessage(context.getString(R.string.beam_no_sleep))
        WeekBars(data)
        return
    }
    val theme = ChartTheme.from(context)
    val stageColors = mapOf(
        SleepData.Stage.AWAKE to Color(theme.awakeSleepColor),
        SleepData.Stage.REM to Color(theme.remSleepColor),
        SleepData.Stage.LIGHT to Color(theme.lightSleepColor),
        SleepData.Stage.DEEP to Color(theme.deepSleepColor),
    )

    LightHeadline(
        formatHm(night.asleepSeconds),
        if (night.score > 0) context.getString(R.string.beam_sleep_score, night.score) else null,
    )

    Hypnogram(night, stageColors)

    LightGroupLabel(context.getString(R.string.beam_stages))
    for (stage in listOf(SleepData.Stage.DEEP, SleepData.Stage.LIGHT, SleepData.Stage.REM, SleepData.Stage.AWAKE)) {
        val seconds = night.seconds(stage)
        val share = if (stage != SleepData.Stage.AWAKE && night.asleepSeconds > 0) {
            "${(seconds * 100 / night.asleepSeconds)}%"
        } else null
        LightStatRow(context.getString(stage.label), formatHm(seconds), share, swatch = stageColors.getValue(stage))
    }

    if (night.hrAvg > 0) {
        LightGroupLabel(context.getString(R.string.beam_heart_rate_asleep))
        LightStatRow(context.getString(R.string.beam_average), "${night.hrAvg} bpm")
        LightStatRow(context.getString(R.string.beam_lowest), "${night.hrMin} bpm")
        LightStatRow(context.getString(R.string.beam_highest), "${night.hrMax} bpm")
    }

    WeekBars(data)
}

/** Four lanes, deepest at the bottom; each stretch of a stage is a bar in its lane. */
@Composable
private fun Hypnogram(night: SleepData.Night, colors: Map<SleepData.Stage, Color>) {
    val context = LocalContext.current
    val lanes = listOf(SleepData.Stage.AWAKE, SleepData.Stage.REM, SleepData.Stage.LIGHT, SleepData.Stage.DEEP)
    val rule = LightThemeTokens.colors.contentSecondary.copy(alpha = 0.3f)
    val start = night.start!!.time / 1000
    val end = night.end!!.time / 1000
    val span = (end - start).coerceAtLeast(1)
    Column(Modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(top = 8.dp)) {
        Row {
            Column(Modifier.width(56.dp)) {
                lanes.forEach {
                    Box(Modifier.height(BeamSizes.chart / 4), contentAlignment = Alignment.CenterStart) {
                        LightText(context.getString(it.label), LightTextVariant.Detail, secondary = true)
                    }
                }
            }
            Canvas(Modifier.weight(1f).height(BeamSizes.chart)) {
                val laneH = size.height / lanes.size
                lanes.indices.forEach { i ->
                    drawLine(rule, Offset(0f, laneH * (i + 1)), Offset(size.width, laneH * (i + 1)), strokeWidth = 1f)
                }
                night.segments.forEach { seg ->
                    val lane = lanes.indexOf(seg.stage)
                    val x0 = (seg.start - start).toFloat() / span * size.width
                    val x1 = (seg.end - start).toFloat() / span * size.width
                    drawRect(
                        colors.getValue(seg.stage),
                        topLeft = Offset(x0, laneH * lane + laneH * 0.18f),
                        size = Size((x1 - x0).coerceAtLeast(1.5f), laneH * 0.64f),
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 56.dp, top = 4.dp)) {
            LightText(clock(night.start), LightTextVariant.Detail, secondary = true)
            Spacer(Modifier.weight(1f))
            LightText(clock(night.end), LightTextVariant.Detail, secondary = true)
        }
    }
}

/** Seven nights of total sleep, oldest left; the selected night solid. */
@Composable
private fun WeekBars(data: SleepData.Screen) {
    val context = LocalContext.current
    if (data.week.all { it.asleepSeconds == 0L }) return
    LightRule(Modifier.padding(top = 16.dp))
    LightGroupLabel(context.getString(R.string.beam_last_7_nights))
    LightWeekBars(
        values = data.week.map { it.asleepSeconds / 3600f },
        letters = data.week.map { it.dayLetter },
        labels = data.week.map { if (it.asleepSeconds > 0) "%.1f".format(it.asleepSeconds / 3600f) else "–" },
    )
    val avg = data.week.filter { it.asleepSeconds > 0 }.map { it.asleepSeconds }.average().toLong()
    LightStatRow(context.getString(R.string.beam_average), formatHm(avg))
}
