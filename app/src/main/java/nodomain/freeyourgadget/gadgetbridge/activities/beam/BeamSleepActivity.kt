package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.dp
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
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFill
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamHero
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamStatGrid
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFigures
import nodomain.freeyourgadget.gadgetbridge.ui.light.FILL
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightThemeTokens
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightWeekBars
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightGridUnitsAsDp
import java.util.Date

/**
 * Beam's sleep screen. Day: hours asleep, bed to wake, the night as four lanes (deepest at the
 * bottom), then time per stage and heart rate. Week: the average and seven nights as bars.
 */
class BeamSleepActivity : BeamDayActivity<SleepData.Screen>() {
    override fun titleRes() = R.string.menuitem_sleep

    override fun load(day: BeamDay) = SleepData.load(device, day)

    // A night belongs to the evening it starts: the one ending this morning is "last night",
    // the one before it "Wed night", then "Mon, Nov 30 night".
    override fun dayTitle(day: BeamDay): String {
        val evening = day.plusDays(-1)
        return when {
            day.isToday -> getString(R.string.beam_last_night)
            evening.startMillis > BeamDay.today().plusDays(-7).startMillis ->
                getString(R.string.beam_night_of, java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(evening.startMillis))
            else -> getString(R.string.beam_night_of, java.text.SimpleDateFormat("EEE, MMM d", java.util.Locale.getDefault()).format(evening.startMillis))
        }
    }

    @Composable
    override fun ColumnScope.Content(data: SleepData.Screen, view: Int) {
        if (view == 0) SleepNight(data) else SleepWeek(data)
    }
}

/** Clock time in the phone's 12/24-hour setting, lowercase am/pm: "10:58 pm". */
fun clockTime(context: Context, date: Date?): String =
    date?.let { android.text.format.DateFormat.getTimeFormat(context).format(it).lowercase() } ?: ""

/** Hours and minutes as a clock reads: "7:42". */
fun formatClock(seconds: Long): String {
    val m = (seconds + 30) / 60
    return "%d:%02d".format(m / 60, m % 60)
}

/** "7h 42m", kept for the board and older screens. */
fun formatHm(seconds: Long): String {
    val m = seconds / 60
    return if (m >= 60) "${m / 60}h ${"%02d".format(m % 60)}m" else "${m}m"
}

/** "Deep" → "deep", "REM" stays. */
fun statWord(word: String): String = if (word == word.uppercase()) word else word.lowercase()

@Composable
private fun ColumnScope.SleepNight(data: SleepData.Screen) {
    val context = LocalContext.current
    val night = data.night
    if (!night.hasSleep) {
        BeamMessage(context.getString(R.string.beam_no_sleep))
        return
    }
    BeamHero(
        formatClock(night.asleepSeconds),
        context.getString(R.string.beam_unit_hrs),
        if (night.score > 0) context.getString(R.string.beam_sleep_score, night.score) else context.getString(R.string.beam_asleep),
    )
    BeamFill { Hypnogram(night) }
    val stats = buildList {
        for (stage in listOf(SleepData.Stage.DEEP, SleepData.Stage.REM, SleepData.Stage.LIGHT, SleepData.Stage.AWAKE)) {
            add("${formatClock(night.seconds(stage))} ${statWord(context.getString(stage.label))}")
        }
        if (night.hrAvg > 0) add(context.getString(R.string.beam_stat_avg_bpm, night.hrAvg))
    }
    BeamFigures(stats)
}

@Composable
private fun ColumnScope.SleepWeek(data: SleepData.Screen) {
    val context = LocalContext.current
    val slept = data.week.filter { it.asleepSeconds > 0 }
    if (slept.isEmpty()) {
        BeamMessage(context.getString(R.string.beam_no_sleep_week))
        return
    }
    val avg = slept.map { it.asleepSeconds }.average().toLong()
    BeamHero(formatClock(avg), context.getString(R.string.beam_unit_hrs), context.getString(R.string.beam_avg_7_nights))
    BeamFill {
        LightWeekBars(
            values = data.week.map { it.asleepSeconds / 3600f },
            letters = data.week.map { it.dayLetter },
            labels = data.week.map { if (it.asleepSeconds > 0) formatClock(it.asleepSeconds) else "–" },
            modifier = Modifier.weight(1f),
            height = FILL,
        )
    }
    BeamFigures(weekFigures(context, slept.map { it.asleepSeconds.toFloat() }, { formatClock(it.toLong()) }))
}

/** Four lanes, deepest at the bottom; each stretch of a stage is a white bar in its lane. */
@Composable
private fun ColumnScope.Hypnogram(night: SleepData.Night) {
    val context = LocalContext.current
    val content = LightThemeTokens.colors.content
    val lanes = listOf(SleepData.Stage.AWAKE, SleepData.Stage.REM, SleepData.Stage.LIGHT, SleepData.Stage.DEEP)
    val start = night.start!!.time / 1000
    val end = night.end!!.time / 1000
    val span = (end - start).coerceAtLeast(1)
    Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = beamInset())) {
        lanes.forEach { stage ->
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(5f.lightGridUnitsAsDp())) {
                    LightText(context.getString(stage.label).uppercase(), LightTextVariant.Caps, maxLines = 1)
                }
                Canvas(Modifier.weight(1f).fillMaxHeight(0.62f)) {
                    night.segments.filter { it.stage == stage }.forEach { seg ->
                        val x0 = (seg.start - start).toFloat() / span * size.width
                        val x1 = (seg.end - start).toFloat() / span * size.width
                        drawRect(content, Offset(x0, 0f), Size((x1 - x0).coerceAtLeast(2f), size.height))
                    }
                }
            }
        }
        // Bed and wake under the lanes, like the 00–24 under every day chart.
        Row(Modifier.fillMaxWidth().padding(start = 5f.lightGridUnitsAsDp(), top = 6.dp)) {
            LightText(clockTime(context, night.start).uppercase(), LightTextVariant.Caps, secondary = true)
            Spacer(Modifier.weight(1f))
            LightText(clockTime(context, night.end).uppercase(), LightTextVariant.Caps, secondary = true)
        }
    }
}
