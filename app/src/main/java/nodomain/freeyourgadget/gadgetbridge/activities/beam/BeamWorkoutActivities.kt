package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamBottomBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFill
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamHero
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamListItem
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamSpace
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamStatGrid
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamFigures
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamTwoLineItem
import nodomain.freeyourgadget.gadgetbridge.ui.light.FILL
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarAction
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

private fun whenLabel(context: Context, date: Date): String =
    "${BeamDay.of(date.time).label(context)} ${clockTime(context, date)}"

/** "Today 7:00 am", "Wed 7:00 am" this week, then "Dec 2": short enough for a list line. */
private fun shortWhen(context: Context, date: Date): String {
    val day = BeamDay.of(date.time)
    val today = BeamDay.today()
    return when {
        day == today || day == today.plusDays(-1) -> whenLabel(context, date)
        day.startMillis > today.plusDays(-7).startMillis ->
            "${SimpleDateFormat("EEE", Locale.getDefault()).format(date)} ${clockTime(context, date)}"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(date)
    }
}

/** "61.00 kg" → "61 kg", "3723.00 kg" → "3,723 kg". */
private fun tidyNumber(s: String): String =
    s.replace(Regex("""(?<=\d)[.,]0+(?=\s|$)"""), "")
        .replace(Regex("""^\d{4,}""")) { java.text.NumberFormat.getIntegerInstance().format(it.value.toLong()) }

/** "42:10" under an hour (minutes), "1:12" over (hours), with the unit to show beside it. */
private fun durationHero(context: Context, seconds: Long): Pair<String, String> =
    if (seconds < 3600) "%d:%02d".format(seconds / 60, seconds % 60) to context.getString(R.string.beam_unit_min)
    else formatClock(seconds) to context.getString(R.string.beam_unit_hrs)

/** "524.93 ft" → "525 ft": nobody reads climb to the hundredth. */
private fun wholeNumber(value: String): String =
    Regex("""(\d+)[.,](\d+)""").replace(value) { m -> Math.round("${m.groupValues[1]}.${m.groupValues[2]}".toDouble()).toString() }

private fun shortDuration(context: Context, seconds: Long): String =
    if (seconds < 3600) context.getString(R.string.beam_duration_m, (seconds + 30) / 60) else formatHm(seconds)

private fun durationSeconds(s: BaseActivitySummary) = (s.endTime.time - s.startTime.time) / 1000

/**
 * Shell for Beam screens that load once: back and title, the next view's name in the corner,
 * content, and an optional bottom bar. View 0 fills the screen unless [scrolls] says otherwise.
 */
abstract class BeamLoadActivity<T : Any> : AbstractGBActivity(), nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen {
    private var data by mutableStateOf<T?>(null)
    private var failed by mutableStateOf(false)
    protected var view by mutableStateOf(0)

    protected abstract fun title(data: T?): String
    protected abstract fun load(): T

    /** Names of the views the corner word cycles through; empty for a single view. */
    protected open fun views(data: T): List<String> = emptyList()
    protected open fun scrolls(data: T, view: Int): Boolean = true
    protected open fun bottom(data: T): (@Composable () -> Unit)? = null

    /** The word in the corner; by default the next of [views]. */
    protected open fun corner(data: T): LightTopBarAction? {
        val names = views(data)
        return if (names.size > 1) LightTopBarAction(
            label = names[(view + 1) % names.size],
            onClick = { view = (view + 1) % names.size },
        ) else null
    }

    /** Back inside the screen (e.g. from a sub-page to its list); false to leave the screen. */
    protected open fun back(): Boolean = false

    @Composable
    protected abstract fun ColumnScope.Content(data: T, view: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!back()) finish()
            }
        })
        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    val current = data
                    BeamScreen(
                        title = title(current),
                        onBack = { if (!back()) finish() },
                        corner = current?.let { corner(it) },
                        bottom = current?.let { bottom(it) },
                        scroll = current == null || scrolls(current, view),
                    ) {
                        when {
                            failed -> BeamMessage(getString(R.string.beam_load_error))
                            current == null -> BeamMessage(getString(R.string.beam_loading))
                            else -> Content(current, view)
                        }
                    }
                }
            }
        })
        reload()
    }

    protected fun reload() {
        view = 0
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

    override fun title(data: Data?) = getString(R.string.beam_board_workouts)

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
    override fun ColumnScope.Content(data: Data, view: Int) {
        if (data.rows.isEmpty()) {
            BeamMessage(getString(R.string.beam_no_workouts))
            return
        }
        val (value, unit) = durationHero(this@BeamWorkoutsActivity, data.weekSeconds)
        BeamHero(value, unit, resources.getQuantityString(R.plurals.beam_workouts_this_week, data.weekCount, data.weekCount))
        Spacer(Modifier.height(BeamSpace.group()))
        data.rows.forEach { row ->
            val second = buildString {
                append(shortWhen(this@BeamWorkoutsActivity, row.start))
                append(" · ").append(shortDuration(this@BeamWorkoutsActivity, row.seconds))
                if (row.distanceMeters > 0) append(" · ").append(WorkoutValueFormatter().formatTileValue(row.distanceMeters, ActivitySummaryEntries.UNIT_METERS))
            }
            BeamTwoLineItem(row.name?.takeIf { it.isNotBlank() } ?: row.kind.getLabel(this@BeamWorkoutsActivity), second, {
                startActivity(Intent(this@BeamWorkoutsActivity, BeamWorkoutActivity::class.java).putExtra(BeamWorkoutActivity.EXTRA_ID, row.id))
            })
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
    data class Strength(val exercises: List<Exercise>, val totals: List<String>)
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
    /** The summary, the MORE list, and the pages it opens. */
    enum class View(val label: Int) {
        SUMMARY(R.string.beam_view_summary), MORE(R.string.beam_view_more), ROUTE(R.string.beam_view_route),
        SETS(R.string.beam_view_sets), SPLITS(R.string.beam_view_splits), CHARTS(R.string.beam_view_charts),
        DETAILS(R.string.beam_view_details),
    }

    data class Data(
        val kind: ActivityKind,
        val name: String?,
        val start: Date,
        val end: Date,
        /** Figures for the summary, number first: "8.4 km", "146 avg bpm". */
        val lines: List<String>,
        val route: List<Pair<Double, Double>>,
        val strength: Strength?,
        val charts: List<ChartBlock>,
        val tables: List<Table>,
        val groups: List<Group>,
        val previousId: Long?,
        val nextId: Long?,
        val routeLines: List<String>,
    ) {
        val hasDetails: Boolean get() = strength != null || tables.isNotEmpty() || charts.isNotEmpty() || groups.isNotEmpty()
    }

    private var workoutId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        workoutId = intent.getLongExtra(EXTRA_ID, -1)
        super.onCreate(savedInstanceState)
    }

    private val page get() = View.entries[view]

    private fun show(p: View) {
        view = p.ordinal
    }

    override fun title(data: Data?): String = when {
        data == null -> getString(R.string.beam_board_workouts)
        page == View.SUMMARY -> data.name?.takeIf { it.isNotBlank() } ?: data.kind.getLabel(this)
        else -> getString(page.label)
    }

    override fun scrolls(data: Data, view: Int) = View.entries[view] == View.DETAILS

    // Same frame as the day pages: the corner word opens more, the bottom bar steps through time
    // (here, from workout to workout) and says when this one was.
    override fun corner(data: Data): LightTopBarAction? =
        if (page != View.SUMMARY || !data.hasDetails) null
        else LightTopBarAction(getString(R.string.beam_view_details), onClick = { show(View.DETAILS) })

    override fun bottom(data: Data): (@Composable () -> Unit)? =
        if (page != View.SUMMARY) null else {
            {
                BeamBottomBar(
                    label = whenLabel(this, data.start),
                    onPrevious = data.previousId?.let { id -> { open(id) } },
                    onNext = { data.nextId?.let { open(it) } },
                    nextEnabled = data.nextId != null,
                )
            }
        }

    // One level: Details and the full-screen route both go straight back to the summary.
    override fun back(): Boolean = if (page == View.SUMMARY) false else { show(View.SUMMARY); true }

    private fun open(id: Long) {
        workoutId = id
        reload()
    }

    override fun load(): Data {
        val id = workoutId
        return GBApplication.acquireDbReadOnly().use { db ->
            val summary = db.daoSession.baseActivitySummaryDao.load(id)
            val dao = db.daoSession.baseActivitySummaryDao
            val previousId = dao.queryBuilder()
                .where(BaseActivitySummaryDao.Properties.DeviceId.eq(summary.deviceId), BaseActivitySummaryDao.Properties.StartTime.lt(summary.startTime))
                .orderDesc(BaseActivitySummaryDao.Properties.StartTime).limit(1).unique()?.id
            val nextId = dao.queryBuilder()
                .where(BaseActivitySummaryDao.Properties.DeviceId.eq(summary.deviceId), BaseActivitySummaryDao.Properties.StartTime.gt(summary.startTime))
                .orderAsc(BaseActivitySummaryDao.Properties.StartTime).limit(1).unique()?.id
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
            fun value(key: String): String? {
                val e = data.get(key) as? ActivitySummarySimpleEntry ?: return null
                val v = e.value ?: return null
                if (v is Number && v.toDouble() == 0.0) return null
                heroKeys += key
                return formatter.formatTileValue(v, e.unit)
            }
            /** "146 bpm" → "146 avg bpm". */
            fun bpm(v: String, word: String) = if (v.endsWith(" bpm")) "${v.dropLast(4)} $word bpm" else "$v $word"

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

            // Four figures, two lines, so the route keeps the room. The rest is under MORE.
            val lines = buildList {
                strength?.let { addAll(it.totals.take(3)) }
                if (strength == null) {
                    value(ActivitySummaryEntries.DISTANCE_METERS)?.let(::add)
                    (if (ActivityKind.isPaceActivity(kind)) value(ActivitySummaryEntries.PACE_AVG_SECONDS_KM)
                    else value(ActivitySummaryEntries.SPEED_AVG))?.let(::add)
                }
                value(ActivitySummaryEntries.HR_AVG)?.let { add(bpm(it, getString(R.string.beam_word_avg))) }
                value(ActivitySummaryEntries.CALORIES_BURNT)?.let(::add)
                if (size < 4) value(ActivitySummaryEntries.TOTAL_ASCENT)?.let { add(getString(R.string.beam_stat_up, wholeNumber(it))) }
                if (size < 4) value(ActivitySummaryEntries.HR_MAX)?.let { add(bpm(it, getString(R.string.beam_word_max))) }
            }.take(4)
            val routeLines = listOfNotNull(
                value(ActivitySummaryEntries.DISTANCE_METERS),
                value(ActivitySummaryEntries.TOTAL_ASCENT)?.let { getString(R.string.beam_stat_up, wholeNumber(it)) },
                value(ActivitySummaryEntries.TOTAL_DESCENT)?.let { getString(R.string.beam_stat_down, wholeNumber(it)) },
            )

            val zoneNames = (1..5).map { getString(R.string.beam_zone, it) }
            val charts = workoutCharts.mapNotNull { c ->
                // Zero readings are dropouts (cadence while stopped, a lost HR fix), not values.
                val pts = c.series.points.filter { it.y.isFinite() && it.y != 0.0 }.map { it.x.toLong() to it.y.toFloat() }
                if (pts.size < 2) return@mapNotNull null
                // A line that only ever climbs (distance so far) says nothing the total doesn't.
                if (pts.zipWithNext().all { (a, b) -> b.second >= a.second }) return@mapNotNull null
                // The workout's own low and high, not the chart's fixed 40–220 scale.
                val lo = pts.minOf { it.second }
                val hi = pts.maxOf { it.second }
                fun label(v: Float) = c.labeler?.invoke(v.toDouble())
                    ?: (Math.round(v).toString() + (c.unitString?.let { " $it" } ?: ""))
                val zones = c.secondsInZone?.let { secs ->
                    (5 downTo 1).filter { it < secs.size && secs[it] > 0 }.map { z ->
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
                // Day samples include stray spikes (210 at the start of a sample run): keep 35–200.
                val hr = samples.filter { utils.isValidHeartRateValue(it.heartRate) && it.heartRate in 35..200 }
                    .map { (it.timestamp - summary.startTime.time / 1000) to it.heartRate.toFloat() }
                if (hr.size < 2) emptyList() else {
                    val hi = hr.maxOf { it.second }
                    val lo = hr.minOf { it.second }
                    listOf(ChartBlock(
                        getString(R.string.beam_heart_rate), hr, lo, if (hi > lo) hi else lo + 1f,
                        "${lo.toInt()}" to "${hi.toInt()}",
                        getString(R.string.beam_bpm, hr.map { it.second }.average().toInt()),
                        null,
                    ))
                }
            }

            val shown = HashSet<String>()
            val groups = ActivitySummaryGroup.buildGroupedList(data).mapNotNull { (groupKey, entries) ->
                val rows = entries.mapNotNull { (key, entry) ->
                    if (key in heroKeys || !shown.add(key)) return@mapNotNull null
                    val simple = entry as? ActivitySummarySimpleEntry ?: return@mapNotNull null
                    val value = simple.value ?: return@mapNotNull null
                    val label = formatter.getStringResourceByName(key)
                    val text = tidyNumber(formatter.formatTileValue(value, simple.unit))
                    if (text.endsWith(" bpm") && label.contains("heart rate", ignoreCase = true)) {
                        "${label.lowercase().replace("heart rate", "").trim()} bpm" to text.removeSuffix(" bpm")
                    } else label to text
                }
                if (rows.isEmpty()) null else Group(formatter.getStringResourceByName(groupKey), rows)
            }

            Data(kind, summary.name, summary.startTime, summary.endTime, lines, route, strength, allCharts, tables, groups, previousId, nextId, routeLines)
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
                reps != null && weight != null && weight > 0 -> "$reps × ${tidyNumber(weightCell.format(formatter))}"
                reps != null -> getString(R.string.beam_reps, reps)
                else -> "–"
            }
            // Numbered within each exercise: Squat starts at set 1, not where Bench press left off.
            val setNo = "${(byExercise[name]?.size ?: 0) + 1}"
            val time = cols.getOrNull(iTime)?.takeIf { it.value() != null }?.format(formatter) ?: ""
            byExercise.getOrPut(name) { ArrayList() }.add(listOf(setNo, load, time))
        }
        val totals = listOfNotNull(
            getString(R.string.beam_stat_sets, rows.size),
            if (totalReps > 0) getString(R.string.beam_reps, totalReps) else null,
            if (volume > 0) getString(R.string.beam_stat_volume, tidyNumber(formatter.formatValue(Math.round(volume).toDouble(), weightUnit ?: ActivitySummaryEntries.UNIT_KG))) else null,
        )
        return Strength(byExercise.map { (k, v) -> Exercise(k, v) }, totals)
    }

    @Composable
    override fun ColumnScope.Content(data: Data, view: Int) {
        val length = (data.end.time - data.start.time) / 1000
        when (View.entries[view]) {
            View.SUMMARY -> {
                val (value, unit) = durationHero(this@BeamWorkoutActivity, length)
                BeamHero(value, unit, null)
                // What this kind of workout is about, stretched through the middle.
                BeamFill {
                    val strength = data.strength
                    when {
                        // Tap the route to see it full screen.
                        data.route.size > 1 -> LightRouteMap(
                            data.route,
                            Modifier.weight(1f).lightClickable { show(View.ROUTE) },
                            height = FILL,
                        )
                        strength != null -> Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(BeamSpace.line(), Alignment.CenterVertically),
                        ) {
                            strength.exercises.take(5).forEach { ex ->
                                BeamStatGrid(listOf(ex.name, getString(R.string.beam_stat_sets, ex.sets.size)))
                            }
                        }
                        data.charts.isNotEmpty() -> data.charts.first().let { chart ->
                            LightLineChart(
                                points = chart.points, from = 0, to = length,
                                min = chart.min, max = chart.max, axisLabels = emptyList(),
                                modifier = Modifier.weight(1f), height = FILL, maxGap = 120,
                            )
                        }
                    }
                }
                BeamStatGrid(data.lines, rows = 2)
            }
            View.ROUTE -> {
                BeamFill { LightRouteMap(data.route, Modifier.weight(1f), height = FILL) }
                BeamFigures(data.routeLines)
            }
            // Everything past the summary on one scrolling page, most useful first: sets or
            // splits, each chart with its figures, then every remaining figure.
            View.DETAILS -> {
                data.strength?.exercises?.forEach { ex ->
                    LightGroupLabel(ex.name)
                    LightTable(
                        listOf(getString(R.string.beam_set), getString(R.string.beam_load), getString(R.string.beam_time)),
                        ex.sets,
                    )
                }
                data.tables.forEach { table ->
                    LightGroupLabel(getString(R.string.beam_view_splits))
                    val (header, rows) = compactSplits(table)
                    LightTable(header, rows)
                }
                data.charts.forEach { chart ->
                    LightGroupLabel(chart.title)
                    LightLineChart(
                        points = chart.points,
                        from = 0,
                        to = length,
                        min = chart.min,
                        max = chart.max,
                        axisLabels = emptyList(),
                        height = 100.dp,
                        maxGap = 300,
                        yLabels = chart.yLabels,
                        yLabelWidth = 64.dp,
                    )
                    val figures = listOfNotNull(chart.average?.let {
                        if (it.endsWith(" bpm")) getString(R.string.beam_stat_avg_bpm_s, it.removeSuffix(" bpm")) else getString(R.string.beam_stat_average, it)
                    }) + (chart.zones?.map { (name, time, _) -> "$time ${name.lowercase()}" } ?: emptyList())
                    Spacer(Modifier.height(BeamSpace.line()))
                    BeamStatGrid(figures)
                }
                val figures = data.groups.flatMap { g -> g.rows.map { (label, value) -> "$value ${statWord(label)}" } }
                if (figures.isNotEmpty()) {
                    LightGroupLabel(getString(R.string.beam_all_figures))
                    BeamStatGrid(figures)
                }
            }
            else -> Unit
        }
    }

    /**
     * Splits read best as three columns (split, pace, bpm), which fit the width as a table. When
     * the watch recorded both a pace (or speed) and a heart rate, keep just those; otherwise the
     * full table is shown and falls back to blocks if it's wide.
     */
    private fun compactSplits(table: Table): Pair<List<String>, List<List<String>>> {
        val pace = table.header.indexOfFirst { it.contains("pace", true) }.takeIf { it > 0 }
            ?: table.header.indexOfFirst { it.contains("speed", true) }.takeIf { it > 0 }
        val heart = table.header.indexOfFirst { it.contains("heart", true) || it.contains("hr", true) }.takeIf { it > 0 }
        if (pace == null || heart == null) return table.header to table.rows
        return listOf("#", table.header[pace], getString(R.string.beam_unit_bpm)) to
            table.rows.map { r -> listOf(r.getOrElse(0) { "" }, r.getOrElse(pace) { "" }, r.getOrElse(heart) { "" }.removeSuffix(" bpm")) }
    }

    companion object {
        const val EXTRA_ID = "beam_workout_id"
    }
}
