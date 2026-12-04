package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.HeartRateUtils
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.WorkoutValueFormatter
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.entries.ActivitySummaryGroup
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.entries.ActivitySummarySimpleEntry
import nodomain.freeyourgadget.gadgetbridge.database.DBHelper
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummary
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummaryDao
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryData
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryEntries
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamDetailScaffold
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightGroupLabel
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightHeadline
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightLineChart
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRule
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStatRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightBoardBlock
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightMetric
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRouteMap
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStatStrip
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTable
import nodomain.freeyourgadget.gadgetbridge.activities.charts.IntervalChartUtils
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.charts.DefaultWorkoutCharts
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.entries.ActivitySummaryTableRowEntry
import nodomain.freeyourgadget.gadgetbridge.model.workout.WorkoutChart
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.res.colorResource
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import nodomain.freeyourgadget.gadgetbridge.util.kotlin.getParcelableCompat
import org.slf4j.LoggerFactory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private val LOG = LoggerFactory.getLogger("BeamWorkouts")

private fun whenLabel(context: Context, date: Date): String {
    val day = BeamDay.of(date.time)
    val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
    return when {
        day.isToday -> "${context.getString(R.string.beam_today)} $time"
        day == BeamDay.today().plusDays(-1) -> "${context.getString(R.string.beam_yesterday)} $time"
        else -> "${SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)} $time"
    }
}

private fun durationSeconds(s: BaseActivitySummary) = (s.endTime.time - s.startTime.time) / 1000

/** Shell for Beam screens that load once: back, title, content. */
abstract class BeamLoadActivity<T : Any> : AbstractGBActivity(), nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen {
    private var data by mutableStateOf<T?>(null)
    private var failed by mutableStateOf(false)

    protected abstract fun title(): String
    protected abstract fun load(): T

    @Composable
    protected abstract fun Content(data: T)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    BeamDetailScaffold(title(), onBack = { finish() }) {
                        val current = data
                        when {
                            failed -> BeamMessage(getString(R.string.beam_load_error))
                            current == null -> BeamMessage(getString(R.string.beam_loading))
                            else -> Content(current)
                        }
                    }
                }
            }
        })
        reload()
    }

    protected fun reload() {
        lifecycleScope.launch {
            try {
                data = withContext(Dispatchers.IO) { load() }
            } catch (e: Exception) {
                LOG.error("Failed to load {}", javaClass.simpleName, e)
                failed = true
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------

/** The last 30 days of workouts, newest first, with this week's totals on top. */
class BeamWorkoutsActivity : BeamLoadActivity<BeamWorkoutsActivity.Data>() {
    data class Row(val id: Long, val kind: ActivityKind, val name: String?, val start: Date, val seconds: Long, val distanceMeters: Double)
    data class Data(val rows: List<Row>, val weekCount: Int, val weekSeconds: Long)

    private val device: GBDevice? by lazy {
        intent.getParcelableCompat<GBDevice>(GBDevice.EXTRA_DEVICE) ?: GBApplication.app().deviceManager.devices.firstOrNull()
    }

    override fun title() = getString(R.string.beam_board_workouts)

    override fun load(): Data {
        val dev = device ?: return Data(emptyList(), 0, 0)
        val since = Date(System.currentTimeMillis() - TimeUnit.DAYS.toMillis(30))
        val summaries = GBApplication.acquireDbReadOnly().use { db ->
            val deviceId = DBHelper.getDevice(dev, db.daoSession).id
            db.daoSession.baseActivitySummaryDao.queryBuilder()
                .where(
                    BaseActivitySummaryDao.Properties.DeviceId.eq(deviceId),
                    BaseActivitySummaryDao.Properties.StartTime.gt(since),
                )
                .orderDesc(BaseActivitySummaryDao.Properties.StartTime)
                .list()
        }
        val rows = summaries.map { s ->
            val distance = runCatching {
                ActivitySummaryData.fromJson(s.summaryData)
                    ?.getNumber(ActivitySummaryEntries.DISTANCE_METERS, 0)?.toDouble() ?: 0.0
            }.getOrDefault(0.0)
            Row(s.id!!, ActivityKind.fromCode(s.activityKind), s.name, s.startTime, durationSeconds(s), distance)
        }
        val weekStart = Calendar.getInstance().apply {
            firstDayOfWeek = Calendar.MONDAY
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.time
        val week = rows.filter { !it.start.before(weekStart) }
        return Data(rows, week.size, week.sumOf { it.seconds })
    }

    @Composable
    override fun Content(data: Data) {
        if (data.rows.isEmpty()) {
            BeamMessage(getString(R.string.beam_no_workouts))
            return
        }
        LightHeadline(formatHm(data.weekSeconds), resources.getQuantityString(R.plurals.beam_workouts_this_week, data.weekCount, data.weekCount))
        LightRule()
        data.rows.forEach { row ->
            WorkoutRow(row) {
                startActivity(Intent(this, BeamWorkoutActivity::class.java).putExtra(BeamWorkoutActivity.EXTRA_ID, row.id))
            }
        }
    }

    @Composable
    private fun WorkoutRow(row: Row, onClick: () -> Unit) {
        val detail = buildString {
            append(whenLabel(this@BeamWorkoutsActivity, row.start))
            if (row.distanceMeters > 0) append(" · ").append(WorkoutValueFormatter().formatTileValue(row.distanceMeters, ActivitySummaryEntries.UNIT_METERS))
        }
        Box(Modifier.fillMaxWidth().lightClickable(onClick = onClick)) {
            LightBoardBlock(LightMetric(label = row.kind.getLabel(this@BeamWorkoutsActivity), value = formatHm(row.seconds), detail = detail))
        }
    }
}

// ---------------------------------------------------------------------------------------------

/**
 * One workout. What the watch recorded for this kind of activity comes first: the route and
 * distance figures for GPS workouts, sets with reps and weight for strength. Then each recorded
 * stream as a chart, laps and other tables, and every remaining figure, grouped.
 */
class BeamWorkoutActivity : BeamLoadActivity<BeamWorkoutActivity.Data>() {
    data class Group(val title: String, val rows: List<Pair<String, String>>)
    data class Table(val title: String, val header: List<String>, val rows: List<List<String>>)
    data class Exercise(val name: String, val sets: List<List<String>>)
    data class Strength(val exercises: List<Exercise>, val totals: List<Pair<String, String>>)
    data class ChartBlock(
        val title: String,
        val points: List<Pair<Long, Float>>,
        val min: Float,
        val max: Float,
        val yLabels: Pair<String, String>,
        val average: String?,
        /** (label, time, bpm floor) per zone, highest first; only on the heart rate chart. */
        val zones: List<Triple<String, String, Int>>?,
    )
    data class Data(
        val kind: ActivityKind,
        val start: Date,
        val end: Date,
        val hero: List<Pair<String, String>>,
        val route: List<Pair<Double, Double>>,
        val strength: Strength?,
        val charts: List<ChartBlock>,
        val tables: List<Table>,
        val groups: List<Group>,
    )

    override fun title() = getString(R.string.beam_board_workouts)

    override fun load(): Data {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        return GBApplication.acquireDbReadOnly().use { db ->
            val summary = db.daoSession.baseActivitySummaryDao.load(id)
            val identifier = summary.device.identifier
            val device = GBApplication.app().deviceManager.devices.first { it.address.equals(identifier, ignoreCase = true) }
            val kind = ActivityKind.fromCode(summary.activityKind)
            val stored = runCatching { ActivitySummaryData.fromJson(summary.summaryData) }.getOrNull()

            val sample = nodomain.freeyourgadget.gadgetbridge.util.BeamSampleData.isSample(device)
            // The sample watch stores its own figures; the test parser would replace them with random ones.
            val parsed = if (sample) null else runCatching {
                device.deviceCoordinator.getActivitySummaryParser(device, this).parseWorkout(summary, true)
            }.getOrNull()
            val data = parsed?.data ?: stored ?: ActivitySummaryData()
            // Keep anything stored that a re-parse doesn't reproduce (e.g. tables written at import).
            stored?.keys?.filterNot { data.has(it) }?.forEach { data.add(it, stored.get(it)) }

            var workoutCharts: List<WorkoutChart> = parsed?.charts ?: emptyList()
            var route = emptyList<Pair<Double, Double>>()
            runCatching {
                val track = if (sample) nodomain.freeyourgadget.gadgetbridge.util.BeamSampleData.track(summary)
                    else device.deviceCoordinator.getActivityTrackProvider(device, this)?.getActivityTrack(summary)
                val points = track?.allPoints
                if (track != null && !points.isNullOrEmpty()) {
                    route = points.mapNotNull { it.location }
                        .filter { it.latitude != 0.0 || it.longitude != 0.0 }
                        .map { it.latitude to it.longitude }
                    if (workoutCharts.isEmpty()) {
                        IntervalChartUtils.addToSummaryData(
                            this, data, IntervalChartUtils.deriveIntervals(track.segments, track.segmentInfos)
                        )
                        workoutCharts = DefaultWorkoutCharts.buildDefaultCharts(this, points, kind, data, device)
                    }
                }
            }.onFailure { LOG.warn("No track for workout {}", id, it) }

            val formatter = WorkoutValueFormatter(kind)
            val heroKeys = mutableSetOf<String>()
            fun stat(key: String, label: Int): Pair<String, String>? {
                val e = data.get(key) as? ActivitySummarySimpleEntry ?: return null
                val v = e.value ?: return null
                if (v is Number && v.toDouble() == 0.0) return null
                heroKeys += key
                return getString(label) to formatter.formatTileValue(v, e.unit)
            }

            val tables = ArrayList<Table>()
            var strength: Strength? = null
            data.keys.map { it to data.get(it) }
                .filter { it.second is ActivitySummaryTableRowEntry }
                .groupBy { (it.second as ActivitySummaryTableRowEntry).group ?: "" }
                .forEach { (group, entries) ->
                    val rowsEntries = entries.map { it.second as ActivitySummaryTableRowEntry }
                    val header = rowsEntries.firstOrNull { it.isHeader }?.columns
                        ?.map { formatter.getStringResourceByName(it.value()?.toString() ?: "") } ?: emptyList()
                    val headerKeys = rowsEntries.firstOrNull { it.isHeader }?.columns?.map { it.value()?.toString() ?: "" } ?: emptyList()
                    val body = rowsEntries.filterNot { it.isHeader }
                    if (group == ActivitySummaryEntries.SETS) {
                        strength = strengthOf(headerKeys, body, formatter)
                    } else {
                        tables += Table(
                            formatter.getStringResourceByName(group),
                            header,
                            body.map { r -> r.columns.map { c -> if (c.value() == null) "–" else c.format(formatter) } },
                        )
                    }
                }

            val hero = when {
                strength != null -> strength!!.totals
                data.hasGps() || data.has(ActivitySummaryEntries.DISTANCE_METERS) -> listOfNotNull(
                    stat(ActivitySummaryEntries.DISTANCE_METERS, R.string.beam_distance),
                    if (ActivityKind.isPaceActivity(kind)) stat(ActivitySummaryEntries.PACE_AVG_SECONDS_KM, R.string.beam_pace)
                    else stat(ActivitySummaryEntries.SPEED_AVG, R.string.beam_speed),
                    stat(ActivitySummaryEntries.TOTAL_ASCENT, R.string.beam_ascent)
                        ?: stat(ActivitySummaryEntries.CALORIES_BURNT, R.string.beam_calories),
                )
                else -> listOfNotNull(
                    stat(ActivitySummaryEntries.CALORIES_BURNT, R.string.beam_calories),
                    stat(ActivitySummaryEntries.HR_AVG, R.string.beam_avg_hr),
                    stat(ActivitySummaryEntries.HR_MAX, R.string.beam_max_hr),
                )
            }

            val zoneNames = (1..5).map { getString(R.string.beam_zone, it) }
            val charts = workoutCharts.mapNotNull { c ->
                val pts = c.series.points.filter { it.y.isFinite() }.map { it.x.toLong() to it.y.toFloat() }
                if (pts.size < 2) return@mapNotNull null
                val lo = c.minimum?.toFloat() ?: pts.minOf { it.second }
                val hi = c.maximum?.toFloat() ?: pts.maxOf { it.second }
                fun label(v: Float) = c.labeler?.invoke(v.toDouble())
                    ?: (Math.round(v).toString() + (c.unitString?.let { " $it" } ?: ""))
                val zones = c.secondsInZone?.let { secs ->
                    (5 downTo 1).filter { it < secs.size }.map { z ->
                        Triple(zoneNames[z - 1], formatHm(secs[z].toLong()), z)
                    }
                }
                ChartBlock(
                    c.title, pts, lo, if (hi > lo) hi else lo + 1f,
                    label(lo) to label(hi),
                    label(pts.map { it.second }.average().toFloat()),
                    zones,
                )
            }

            // No streams from the watch's file: fall back to heart rate from the day's samples.
            val allCharts = if (charts.isNotEmpty()) charts else {
                @Suppress("UNCHECKED_CAST")
                val samples = (device.deviceCoordinator.getSampleProvider(device, db.daoSession)
                    ?.getAllActivitySamples((summary.startTime.time / 1000).toInt(), (summary.endTime.time / 1000).toInt())
                    ?: emptyList()) as List<ActivitySample>
                val utils = HeartRateUtils.getInstance()
                val hr = samples.filter { utils.isValidHeartRateValue(it.heartRate) }
                    .map { (it.timestamp - summary.startTime.time / 1000) to it.heartRate.toFloat() }
                if (hr.size < 2) emptyList() else {
                    val hi = hr.maxOf { it.second } + 10f
                    listOf(ChartBlock(
                        getString(R.string.beam_heart_rate), hr, 40f, hi,
                        "40" to "${hi.toInt()}",
                        getString(R.string.beam_bpm, hr.map { it.second }.average().toInt()),
                        null,
                    ))
                }
            }

            val groups = ActivitySummaryGroup.buildGroupedList(data).mapNotNull { (groupKey, entries) ->
                val rows = entries.mapNotNull { (key, entry) ->
                    if (key in heroKeys) return@mapNotNull null
                    val simple = entry as? ActivitySummarySimpleEntry ?: return@mapNotNull null
                    val value = simple.value ?: return@mapNotNull null
                    formatter.getStringResourceByName(key) to formatter.formatTileValue(value, simple.unit)
                }
                if (rows.isEmpty()) null else Group(formatter.getStringResourceByName(groupKey), rows)
            }

            Data(kind, summary.startTime, summary.endTime, hero, route, strength, allCharts, tables, groups)
        }
    }

    /** Groups sets by exercise and totals sets, reps and volume (reps × weight). */
    private fun strengthOf(
        headerKeys: List<String>,
        rows: List<ActivitySummaryTableRowEntry>,
        formatter: WorkoutValueFormatter,
    ): Strength {
        val iSet = headerKeys.indexOf("set")
        val iCat = headerKeys.indexOf("category")
        val iReps = headerKeys.indexOf("workout_set_reps")
        val iWeight = headerKeys.indexOf("menuitem_weight")
        val iTime = headerKeys.indexOf("activity_detail_duration_label")
        var totalReps = 0
        var volume = 0.0
        var weightUnit: String? = null
        val byExercise = LinkedHashMap<String, MutableList<List<String>>>()
        rows.forEachIndexed { n, r ->
            val cols = r.columns
            val name = cols.getOrNull(iCat)?.value()?.toString()?.takeIf { it.isNotBlank() }
                ?: getString(R.string.beam_exercise)
            val reps = cols.getOrNull(iReps)?.value()?.toString()?.toIntOrNull()
            val weightCell = cols.getOrNull(iWeight)
            val weight = (weightCell?.value() as? Number)?.toDouble()
            if (reps != null) totalReps += reps
            if (reps != null && weight != null) {
                volume += reps * weight
                weightUnit = weightUnit ?: weightCell.unit()
            }
            val load = when {
                reps != null && weight != null && weight > 0 -> "$reps × ${weightCell.format(formatter)}"
                reps != null -> getString(R.string.beam_reps, reps)
                else -> "–"
            }
            val setNo = cols.getOrNull(iSet)?.value()?.let { (it as? Number)?.toInt()?.toString() ?: it.toString() } ?: "${n + 1}"
            val time = cols.getOrNull(iTime)?.takeIf { it.value() != null }?.format(formatter) ?: ""
            byExercise.getOrPut(name) { ArrayList() }.add(listOf(setNo, load, time))
        }
        val totals = listOfNotNull(
            getString(R.string.beam_sets) to rows.size.toString(),
            if (totalReps > 0) getString(R.string.beam_reps_label) to totalReps.toString() else null,
            if (volume > 0) getString(R.string.beam_volume) to formatter.formatValue(volume, weightUnit ?: ActivitySummaryEntries.UNIT_KG) else null,
        )
        return Strength(byExercise.map { (k, v) -> Exercise(k, v) }, totals)
    }

    @Composable
    override fun Content(data: Data) {
        val end = SimpleDateFormat("HH:mm", Locale.getDefault()).format(data.end)
        LightHeadline(
            formatHm((data.end.time - data.start.time) / 1000),
            "${data.kind.getLabel(this)} · ${whenLabel(this, data.start)}–$end",
        )
        LightStatStrip(data.hero)

        // What this kind of workout is about, first.
        if (data.route.size > 1) {
            LightRouteMap(data.route, Modifier.padding(top = 8.dp))
        }
        data.strength?.let { s ->
            s.exercises.forEach { ex ->
                LightGroupLabel(ex.name)
                LightTable(
                    listOf(getString(R.string.beam_set), getString(R.string.beam_load), getString(R.string.beam_time)),
                    ex.sets,
                )
            }
        }

        val zoneColors = listOf(
            R.color.hr_zone_warm_up_color, R.color.hr_zone_easy_color, R.color.hr_zone_aerobic_color,
            R.color.hr_zone_threshold_color, R.color.hr_zone_maximum_color,
        )
        for (chart in data.charts) {
            LightGroupLabel(chart.title)
            LightLineChart(
                points = chart.points,
                from = 0,
                to = (data.end.time - data.start.time) / 1000,
                min = chart.min,
                max = chart.max,
                axisLabels = emptyList(),
                maxGap = 120,
                yLabels = chart.yLabels,
                yLabelWidth = 64.dp,
            )
            chart.average?.let { LightStatRow(getString(R.string.beam_average), it) }
            chart.zones?.forEach { (name, time, z) ->
                LightStatRow(name, time, swatch = colorResource(zoneColors[z - 1]))
            }
        }

        for (table in data.tables) {
            LightGroupLabel(table.title)
            LightTable(table.header, table.rows)
        }

        for (group in data.groups) {
            LightGroupLabel(group.title)
            group.rows.forEach { (label, value) -> LightStatRow(label, value) }
        }
        Spacer(Modifier.height(8.dp))
    }

    companion object {
        const val EXTRA_ID = "beam_workout_id"
    }
}
