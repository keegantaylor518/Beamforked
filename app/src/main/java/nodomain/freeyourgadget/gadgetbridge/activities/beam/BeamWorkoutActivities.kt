package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.clickable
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
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStateMessage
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
abstract class BeamLoadActivity<T : Any> : AbstractGBActivity() {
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
                            failed -> LightStateMessage(getString(R.string.beam_load_error))
                            current == null -> LightStateMessage(getString(R.string.beam_loading))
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
            LightStateMessage(getString(R.string.beam_no_workouts))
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
        Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = beamInset()).padding(vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    LightText(row.kind.getLabel(this@BeamWorkoutsActivity), LightTextVariant.Copy, Modifier.weight(1f))
                    LightText(formatHm(row.seconds), LightTextVariant.Copy)
                    LightText("  ›", LightTextVariant.Copy, secondary = true)
                }
                LightText(detail, LightTextVariant.Detail, secondary = true)
            }
            LightRule()
        }
    }
}

// ---------------------------------------------------------------------------------------------

/** One workout: duration, heart rate through it, then every figure the watch recorded, grouped. */
class BeamWorkoutActivity : BeamLoadActivity<BeamWorkoutActivity.Data>() {
    data class Group(val title: String, val rows: List<Pair<String, String>>)
    data class Data(
        val kind: ActivityKind,
        val start: Date,
        val end: Date,
        val hr: List<Pair<Long, Float>>,
        val hrAvg: Int,
        val hrMax: Int,
        val groups: List<Group>,
    )

    private var titleText = ""

    override fun title() = titleText.ifEmpty { getString(R.string.beam_board_workouts) }

    override fun load(): Data {
        val id = intent.getLongExtra(EXTRA_ID, -1)
        return GBApplication.acquireDbReadOnly().use { db ->
            val summary = db.daoSession.baseActivitySummaryDao.load(id)
            val identifier = summary.device.identifier
            val device = GBApplication.app().deviceManager.devices.first { it.address.equals(identifier, ignoreCase = true) }
            val kind = ActivityKind.fromCode(summary.activityKind)

            val summaryData = runCatching {
                device.deviceCoordinator.getActivitySummaryParser(device, this).parseWorkout(summary, true).data
            }.getOrElse { ActivitySummaryData.fromJson(summary.summaryData) ?: ActivitySummaryData() }

            val formatter = WorkoutValueFormatter(kind)
            val groups = ActivitySummaryGroup.buildGroupedList(summaryData).mapNotNull { (groupKey, entries) ->
                val rows = entries.mapNotNull { (key, entry) ->
                    val simple = entry as? ActivitySummarySimpleEntry ?: return@mapNotNull null
                    val value = simple.value ?: return@mapNotNull null
                    formatter.getStringResourceByName(key) to formatter.formatTileValue(value, simple.unit)
                }
                if (rows.isEmpty()) null else Group(formatter.getStringResourceByName(groupKey), rows)
            }

            @Suppress("UNCHECKED_CAST")
            val samples = (device.deviceCoordinator.getSampleProvider(device, db.daoSession)
                ?.getAllActivitySamples((summary.startTime.time / 1000).toInt(), (summary.endTime.time / 1000).toInt())
                ?: emptyList()) as List<ActivitySample>
            val utils = HeartRateUtils.getInstance()
            val hr = samples.filter { utils.isValidHeartRateValue(it.heartRate) }
            Data(
                kind, summary.startTime, summary.endTime,
                hr.map { it.timestamp.toLong() to it.heartRate.toFloat() },
                if (hr.isEmpty()) 0 else hr.map { it.heartRate }.average().toInt(),
                hr.maxOfOrNull { it.heartRate } ?: 0,
                groups,
            )
        }
    }

    @Composable
    override fun Content(data: Data) {
        val end = SimpleDateFormat("HH:mm", Locale.getDefault()).format(data.end)
        LightHeadline(
            formatHm((data.end.time - data.start.time) / 1000),
            "${data.kind.getLabel(this)} · ${whenLabel(this, data.start)}–$end",
        )
        if (data.hr.size > 1) {
            LightGroupLabel(getString(R.string.beam_heart_rate))
            LightLineChart(
                points = data.hr,
                from = data.start.time / 1000,
                to = data.end.time / 1000,
                min = 40f,
                max = (data.hrMax + 10).toFloat(),
                axisLabels = emptyList(),
                guide = data.hrAvg.toFloat(),
                maxGap = 5 * 60,
                yLabels = "40" to "${data.hrMax + 10}",
            )
            LightStatRow(getString(R.string.beam_average), getString(R.string.beam_bpm, data.hrAvg))
            LightStatRow(getString(R.string.beam_highest), getString(R.string.beam_bpm, data.hrMax))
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
