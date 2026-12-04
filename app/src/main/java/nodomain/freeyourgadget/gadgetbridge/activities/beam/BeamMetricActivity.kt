package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.runBlocking
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFill
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamHero
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamStatGrid
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFigures
import nodomain.freeyourgadget.gadgetbridge.ui.light.FILL
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightBarStrip
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightMetric
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightThemeTokens
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightWeekBars
import nodomain.freeyourgadget.gadgetbridge.util.Prefs
import nodomain.freeyourgadget.gadgetbridge.widgets.DashboardQuery
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetConfig
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetDataScope
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetInstance
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetLayoutStore
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetRegistry
import nodomain.freeyourgadget.gadgetbridge.widgets.impl.GaugeWidget
import nodomain.freeyourgadget.gadgetbridge.widgets.impl.StepsWidget
import nodomain.freeyourgadget.gadgetbridge.widgets.impl.DistanceWidget
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Beam's page for any board stat that has no page of its own (steps, distance, HRV, SpO2, weight,
 * VO2 max, ...). It asks the stat's own widget for each of the last seven days, so whatever the
 * device records is what shows:
 *
 * - the selected day's value as the hero,
 * - the seven days as bars filling the middle (or, for steps and distance, the day hour by hour,
 *   with WEEK in the corner for the bars),
 * - the week's average, high and low, number first.
 */
class BeamMetricActivity : BeamDayActivity<BeamMetricActivity.Data>() {

    data class Day(val letter: String, val metric: LightMetric?, val number: Float?)

    data class Data(
        val title: String,
        val days: List<Day>,
        /** Steps per hour for the selected day, when the stat is built from steps. */
        val hourly: List<Pair<Long, Float>>?,
        val dayStart: Long,
    ) {
        val selected: Day get() = days.last()
    }

    private val widget: GaugeWidget<*>? by lazy {
        WidgetRegistry.byId(intent.getStringExtra(EXTRA_WIDGET) ?: "") as? GaugeWidget<*>
    }

    override fun titleRes() = widget?.label ?: R.string.app_name

    private val weeksOnly get() = !(widget === StepsWidget || widget === DistanceWidget)

    // Slow stats (weight, VO2 max) are read by the week, so ‹ › move a week at a time.
    override fun stepDays() = if (weeksOnly) 7 else 1

    override fun dayTitle(day: BeamDay): String = if (!weeksOnly) day.label(this) else {
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault())
        if (day.isToday) getString(R.string.beam_this_week) else "${fmt.format(day.plusDays(-6).startMillis)} – ${fmt.format(day.startMillis)}"
    }

    override fun views(): List<Int> =
        if (widget === StepsWidget || widget === DistanceWidget) listOf(R.string.beam_view_day, R.string.beam_view_week)
        else listOf(R.string.beam_view_week)

    override fun load(day: BeamDay): Data {
        val w = widget ?: return Data("", emptyList(), null, day.startTs.toLong())
        val title = getString(w.label)
        val config = config(w)
        val devices = config.resolveDevices(w).ifEmpty { listOf(device) }
        val now = (System.currentTimeMillis() / 1000).toInt()
        val letter = SimpleDateFormat("EEEEE", Locale.getDefault())
        val days = (6 downTo 0).map { back ->
            val d = day.plusDays(-back)
            val to = minOf(now, d.endTs)
            val metric = runCatching {
                runBlocking {
                    @Suppress("UNCHECKED_CAST")
                    val gauge = w as GaugeWidget<Any?>
                    val data = gauge.loadData(WidgetDataScope(DashboardQuery(to - 86400, to), devices), config)
                    gauge.lightMetric(this@BeamMetricActivity, data, title)
                }
            }.getOrNull()
            Day(letter.format(d.startMillis), metric, metric?.let { numberOf(it.value) })
        }
        val hourly = if (w === StepsWidget || w === DistanceWidget) runCatching {
            runBlocking {
                WidgetDataScope(DashboardQuery(day.startTs, day.endTs), devices)
                    .let { scope -> devices.flatMap { scope.allSamples(it) } }
                    .filter { it.steps > 0 }
                    .groupBy { (it.timestamp - day.startTs) / 3600 }
                    .map { (hour, samples) -> (day.startTs + hour * 3600L) to samples.sumOf { it.steps }.toFloat() }
            }
        }.getOrNull() else null
        return Data(title, days, hourly, day.startTs.toLong())
    }

    /** The board line's own settings (which devices), or every device that records this stat. */
    private fun config(w: GaugeWidget<*>): WidgetConfig {
        val id = intent.getStringExtra(EXTRA_INSTANCE)
        val instance = WidgetLayoutStore.load().firstOrNull { it.instanceId == id }
            ?: WidgetInstance(id ?: "beam", w.id, 1)
        return WidgetConfig(instance, Prefs(GBApplication.getWidgetSharedPrefs(instance.instanceId)), true, emptySet())
    }

    /** Daily totals are read from zero; levels that barely move (VO2 max, weight) from just under the lowest day. */
    private val isTotal get() = widget?.id in setOf(StepsWidget.id, DistanceWidget.id, "calories_active", "calories_segmented", "activetime")

    @Composable
    override fun ColumnScope.Content(data: Data, view: Int) {
        val context = LocalContext.current
        val metric = data.selected.metric
        val isWeek = views()[view] == R.string.beam_view_week
        val have = data.days.filter { it.number != null }
        val (_, unit) = split((metric ?: have.lastOrNull()?.metric)?.value ?: "", data.title)
        // The title already names the stat; only a real unit (km, kg, %) goes beside the number.
        val heroUnit = unit?.takeUnless { it == data.title.uppercase() }
        val format = formatter(data)

        val hourly = data.hourly
        if (!isWeek && hourly != null) {
            if (metric == null || hourly.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_day))
            BeamHero(split(metric.value, data.title).first, heroUnit, metric.target?.let { context.getString(R.string.beam_of_goal, it) } ?: metric.detail)
            val content = LightThemeTokens.colors.content
            BeamFill {
                LightBarStrip(
                    bars = hourly.map { (t, v) -> Triple(t, v, content) },
                    from = data.dayStart,
                    to = data.dayStart + 86400,
                    max = hourly.maxOf { it.second }.coerceAtLeast(1f),
                    axisLabels = nodomain.freeyourgadget.gadgetbridge.ui.light.DAY_AXIS,
                    barSeconds = 2400,
                    modifier = Modifier.weight(1f),
                    height = FILL,
                )
            }
            // About the day itself, like every other DAY view.
            val peak = hourly.maxBy { it.second }
            BeamFigures(
                listOf(
                    context.getString(R.string.beam_stat_hours_moving, hourly.count { it.second >= 250f }),
                    context.getString(
                        R.string.beam_stat_peak_hour,
                        NumberFormat.getIntegerInstance().format(peak.second.toInt()),
                        clockTime(context, java.util.Date(peak.first * 1000)),
                    ),
                ),
            )
            return
        }

        // WEEK: the 7-day average on top, the days as bars, then avg / high / low / days recorded.
        if (have.isEmpty()) return BeamMessage(context.getString(R.string.beam_no_data_week))
        val values = have.map { it.number!! }
        BeamHero(format(values.average().toFloat()), heroUnit, context.getString(R.string.beam_avg_7_days))
        BeamFill {
            LightWeekBars(
                values = data.days.map { it.number ?: 0f },
                letters = data.days.map { it.letter },
                labels = data.days.map { d -> d.number?.let { n -> barLabel(n, d.metric!!.value, data.title) } ?: "–" },
                modifier = Modifier.weight(1f),
                height = FILL,
                zeroBased = isTotal,
            )
        }
        val suffix = heroUnit?.let { " ${it.lowercase()}" } ?: ""
        BeamFigures(weekFigures(context, values, { format(it) + suffix }))
    }

    /** A bar's label: as the stat reads, but thousands as "10.4k" so seven fit across. */
    private fun barLabel(n: Float, value: String, title: String): String =
        if (n >= 1000f && ':' !in value) "%.1fk".format(n / 1000f).replace(".0k", "k") else split(value, title).first

    /** Formats like the stat itself: clock times as h:mm, whole numbers with grouping, else one decimal. */
    private fun formatter(data: Data): (Float) -> String {
        val have = data.days.filter { it.number != null }
        val clock = have.any { it.metric!!.value.contains(':') }
        val whole = have.all { it.number!! % 1f == 0f }
        return { v ->
            when {
                clock -> formatClock((v * 3600).toLong())
                whole -> NumberFormat.getIntegerInstance().format(Math.round(v))
                else -> "%.1f".format(v)
            }
        }
    }

    companion object {
        const val EXTRA_WIDGET = "beam_widget"
        const val EXTRA_INSTANCE = "beam_widget_instance"

        fun intent(context: Context, widgetId: String, instanceId: String, device: GBDevice?, timestamp: Int): Intent =
            BeamDayActivity.intent(context, BeamMetricActivity::class.java, device, timestamp)
                .putExtra(EXTRA_WIDGET, widgetId)
                .putExtra(EXTRA_INSTANCE, instanceId)

        private val NUMBER = Regex("""^([+−-]?\d[\d.,:]*)\s*(.*)$""")

        /** "5.2 km" → ("5.2", "KM"); "8,432" → ("8,432", label); anything else stays whole. */
        fun split(value: String, label: String): Pair<String, String?> {
            val m = NUMBER.find(value.trim()) ?: return value to null
            val rest = m.groupValues[2].trim()
            // "42.0" → "42": a trailing .0 is noise on a screen this small.
            return m.groupValues[1].replace(Regex("""(?<=\d)[.,]0$"""), "") to (rest.ifBlank { label }).uppercase()
        }

        /** A number for the bars: "7:42" → 7.7, "8,432" → 8432, "72.4 kg" → 72.4, "—" → null. */
        fun numberOf(value: String): Float? {
            val raw = NUMBER.find(value.trim())?.groupValues?.get(1)?.replace('−', '-') ?: return null
            if (':' in raw) {
                val (h, m) = raw.split(':').let { (it.getOrNull(0)?.toFloatOrNull() ?: return null) to (it.getOrNull(1)?.toFloatOrNull() ?: 0f) }
                return h + m / 60f
            }
            val normal = if (Regex("""^-?\d{1,3}(,\d{3})+$""").matches(raw)) raw.replace(",", "") else raw.replace(',', '.')
            return normal.toFloatOrNull()
        }
    }
}
