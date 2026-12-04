package nodomain.freeyourgadget.gadgetbridge.util

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.database.DBHelper
import nodomain.freeyourgadget.gadgetbridge.devices.DeviceManager
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummary
import nodomain.freeyourgadget.gadgetbridge.entities.BaseActivitySummaryDao
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.DeviceType
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryData
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySummaryEntries
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.entries.ActivitySummaryTableBuilder
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.entries.ActivitySummaryValue
import org.slf4j.LoggerFactory
import java.util.Date
import kotlin.math.roundToLong
import nodomain.freeyourgadget.gadgetbridge.model.ActivityPoint
import nodomain.freeyourgadget.gadgetbridge.model.ActivityTrack
import nodomain.freeyourgadget.gadgetbridge.model.GPSCoordinate
import java.util.concurrent.TimeUnit

/**
 * Debug-build helper so the board can be tried without a watch, e.g. in the emulator.
 *
 * Adds Gadgetbridge's test device, which generates sleep, heart rate, stress and Body Battery
 * samples on the fly, plus two weeks of stored workouts (the test device has none of its own).
 */
object BeamSampleData {
    private val LOG = LoggerFactory.getLogger(BeamSampleData::class.java)
    const val MAC = "BE:AA:00:00:00:01"

    @JvmStatic
    fun isSample(device: GBDevice) = device.address.equals(MAC, ignoreCase = true)

    private fun hasRoute(kind: ActivityKind) = kind in setOf(
        ActivityKind.RUNNING, ActivityKind.CYCLING, ActivityKind.HIKING, ActivityKind.WALKING,
    )

    /** Typical moving speed in m/s for each sample kind. */
    private fun speedOf(kind: ActivityKind) = when (kind) {
        ActivityKind.RUNNING -> 3.0
        ActivityKind.CYCLING -> 7.2
        ActivityKind.HIKING -> 1.25
        else -> 1.45
    }

    /**
     * A believable GPS track for a sample workout: an irregular loop (not a circle), rolling
     * hills, heart rate that warms up and drifts with effort, speed slowing on climbs, and for
     * runs a few faster intervals. Deterministic per workout, so it looks the same every time.
     */
    @JvmStatic
    fun track(summary: BaseActivitySummary): ActivityTrack? {
        val kind = ActivityKind.fromCode(summary.activityKind)
        if (!hasRoute(kind)) return null
        val rnd = java.util.Random(summary.startTime.time)
        val start = summary.startTime.time
        val seconds = ((summary.endTime.time - start) / 1000).toInt()
        val base = speedOf(kind)
        val loopMeters = base * seconds
        val radius = loopMeters / (2 * Math.PI * 1.08)
        val lat0 = 38.71 + rnd.nextDouble() * 0.03
        val lon0 = -9.14 + rnd.nextDouble() * 0.03
        val phase1 = rnd.nextDouble() * 6.28
        val phase2 = rnd.nextDouble() * 6.28
        val mPerDegLon = 111_320.0 * kotlin.math.cos(Math.toRadians(lat0))
        val intervals = kind == ActivityKind.RUNNING && seconds > 30 * 60

        val track = ActivityTrack()
        track.setName(kind.name)
        track.setBaseTime(summary.startTime)
        var distance = 0.0
        var prevAlt = 0.0
        for (s in 0 until seconds step 5) {
            val p = s.toDouble() / seconds
            val theta = p * 2 * Math.PI
            val r = radius * (1 + 0.22 * kotlin.math.sin(3 * theta + phase1) + 0.08 * kotlin.math.sin(7 * theta + phase2))
            val x = r * kotlin.math.cos(theta) - radius
            val y = r * kotlin.math.sin(theta)
            val alt = 40 + 25 * kotlin.math.sin(2 * theta + phase1) + 8 * kotlin.math.sin(9 * theta)
            val climb = if (s == 0) 0.0 else (alt - prevAlt)
            prevAlt = alt
            val inInterval = intervals && p in 0.35..0.75 && ((p - 0.35) * 20).toInt() % 2 == 0
            val warm = (s / 600.0).coerceAtMost(1.0)
            var speed = base * (0.92 + 0.08 * warm) * (1 - climb.coerceIn(-1.5, 1.5) * 0.08)
            if (inInterval) speed *= 1.18
            speed *= 0.97 + rnd.nextDouble() * 0.06
            distance += speed * 5
            val hrBase = when (kind) {
                ActivityKind.CYCLING -> 128
                ActivityKind.RUNNING -> 146
                ActivityKind.HIKING -> 118
                else -> 102
            }
            val hr = (95 + (hrBase - 95) * warm + (if (inInterval) 18 else 0) + climb * 2.5 + p * 6 + rnd.nextGaussian() * 1.5).toInt()
            val point = ActivityPoint(Date(start + s * 1000L))
            point.location = GPSCoordinate(lon0 + y / mPerDegLon, lat0 + x / 111_320.0, alt)
            point.altitude = alt
            point.distance = distance
            point.speed = speed.toFloat()
            point.heartRate = hr
            point.cadence = when (kind) {
                ActivityKind.CYCLING -> (84 + rnd.nextGaussian() * 3).toInt()
                ActivityKind.RUNNING -> (172 + (if (inInterval) 8 else 0) + rnd.nextGaussian() * 2).toInt()
                else -> (112 + rnd.nextGaussian() * 3).toInt()
            }
            track.addTrackPoint(point)
        }
        return track
    }

    /** Summary figures and per-km splits computed from the sample track. */
    private fun routeSummary(summary: BaseActivitySummary): ActivitySummaryData? {
        val kind = ActivityKind.fromCode(summary.activityKind)
        val points = track(summary)?.allPoints ?: return null
        val data = ActivitySummaryData()
        data.setHasGps(true)
        val seconds = (summary.endTime.time - summary.startTime.time) / 1000.0
        val distance = points.last().distance
        val hrs = points.map { it.heartRate }
        var up = 0.0
        var down = 0.0
        points.zipWithNext { a, b -> val d = b.altitude - a.altitude; if (d > 0) up += d else down -= d }
        data.add(ActivitySummaryEntries.DISTANCE_METERS, distance.roundToLong(), ActivitySummaryEntries.UNIT_METERS)
        data.add(ActivitySummaryEntries.ACTIVE_SECONDS, seconds.roundToLong(), ActivitySummaryEntries.UNIT_SECONDS)
        data.add(ActivitySummaryEntries.SPEED_AVG, distance / seconds, ActivitySummaryEntries.UNIT_METERS_PER_SECOND)
        if (ActivityKind.isPaceActivity(kind)) {
            data.add(ActivitySummaryEntries.PACE_AVG_SECONDS_KM, (seconds / (distance / 1000)).roundToLong(), ActivitySummaryEntries.UNIT_SECONDS_PER_KM)
        }
        data.add(ActivitySummaryEntries.TOTAL_ASCENT, up.roundToLong(), ActivitySummaryEntries.UNIT_METERS)
        data.add(ActivitySummaryEntries.TOTAL_DESCENT, down.roundToLong(), ActivitySummaryEntries.UNIT_METERS)
        data.add(ActivitySummaryEntries.HR_AVG, hrs.average().roundToLong(), ActivitySummaryEntries.UNIT_BPM)
        data.add(ActivitySummaryEntries.HR_MAX, hrs.max(), ActivitySummaryEntries.UNIT_BPM)
        data.add(ActivitySummaryEntries.HR_MIN, hrs.min(), ActivitySummaryEntries.UNIT_BPM)
        data.add(ActivitySummaryEntries.CADENCE_AVG, points.map { it.cadence }.average().roundToLong(), ActivitySummaryEntries.UNIT_SPM)
        data.add(ActivitySummaryEntries.CALORIES_BURNT, (seconds / 60 * if (kind == ActivityKind.RUNNING) 11.5 else 8.0).roundToLong(), ActivitySummaryEntries.UNIT_KCAL)

        // Splits: every km (every 5 km on the bike).
        val splitMeters = if (kind == ActivityKind.CYCLING) 5000.0 else 1000.0
        val pace = ActivityKind.isPaceActivity(kind)
        val table = ActivitySummaryTableBuilder(
            ActivitySummaryEntries.GROUP_INTERVALS, "intervals_header",
            listOf("#", "Distance", if (pace) "Pace" else "Speed", "heart_rate", "pref_header_time"),
        )
        var from = 0
        var n = 1
        for (i in points.indices) {
            val done = i == points.lastIndex
            if (points[i].distance - points[from].distance >= splitMeters || done) {
                val seg = points.subList(from, i + 1)
                val meters = seg.last().distance - seg.first().distance
                val secs = (seg.last().time.time - seg.first().time.time) / 1000.0
                if (meters > 50 && secs > 0) {
                    table.addRow("interval_$n", listOf(
                        ActivitySummaryValue(n, ActivitySummaryEntries.UNIT_NONE),
                        ActivitySummaryValue(meters, ActivitySummaryEntries.UNIT_METERS),
                        if (pace) ActivitySummaryValue(secs / (meters / 1000), ActivitySummaryEntries.UNIT_SECONDS_PER_KM)
                        else ActivitySummaryValue(meters / secs, ActivitySummaryEntries.UNIT_METERS_PER_SECOND),
                        ActivitySummaryValue(seg.map { it.heartRate }.average().roundToLong(), ActivitySummaryEntries.UNIT_BPM),
                        ActivitySummaryValue(secs.roundToLong(), ActivitySummaryEntries.UNIT_SECONDS),
                    ))
                    n++
                }
                from = i
            }
        }
        table.addToSummaryData(data)
        return data
    }

    private data class Plan(val daysAgo: Int, val hour: Int, val minutes: Int, val kind: ActivityKind)

    private val PLANS = listOf(
        Plan(0, 7, 42, ActivityKind.RUNNING),
        Plan(1, 18, 55, ActivityKind.STRENGTH_TRAINING),
        Plan(2, 7, 35, ActivityKind.RUNNING),
        Plan(3, 17, 70, ActivityKind.CYCLING),
        Plan(5, 8, 48, ActivityKind.STRENGTH_TRAINING),
        Plan(6, 9, 95, ActivityKind.HIKING),
        Plan(8, 7, 40, ActivityKind.RUNNING),
        Plan(9, 18, 52, ActivityKind.STRENGTH_TRAINING),
        Plan(11, 7, 30, ActivityKind.WALKING),
        Plan(12, 17, 60, ActivityKind.CYCLING),
    )

    /** A logged lifting session the way Garmin's parser stores it: one table row per set. */
    private fun strengthSets(seed: Int): ActivitySummaryData {
        val data = ActivitySummaryData()
        val table = ActivitySummaryTableBuilder(
            ActivitySummaryEntries.SETS, "sets_header",
            listOf("set", "category", "workout_set_reps", "menuitem_weight", "activity_detail_duration_label"),
        )
        val plan = listOf(
            Triple("Bench press", 8, 60.0 + seed),
            Triple("Squat", 5, 90.0 + seed),
            Triple("Bent-over row", 10, 50.0),
        )
        var n = 1
        for ((name, reps, kg) in plan) {
            repeat(3) {
                table.addRow("set_$n", listOf(
                    ActivitySummaryValue(n, ActivitySummaryEntries.UNIT_NONE),
                    ActivitySummaryValue(name, ActivitySummaryEntries.UNIT_NONE),
                    ActivitySummaryValue((reps - it).toString()),
                    ActivitySummaryValue(kg, ActivitySummaryEntries.UNIT_KG),
                    ActivitySummaryValue(40L + 5 * it, ActivitySummaryEntries.UNIT_SECONDS),
                ))
                n++
            }
        }
        table.addToSummaryData(data)
        data.add(ActivitySummaryEntries.HR_AVG, 108 + seed, ActivitySummaryEntries.UNIT_BPM)
        data.add(ActivitySummaryEntries.HR_MAX, 152 + seed, ActivitySummaryEntries.UNIT_BPM)
        data.add(ActivitySummaryEntries.CALORIES_BURNT, 310 + 7 * seed, ActivitySummaryEntries.UNIT_KCAL)
        return data
    }

    @JvmStatic
    fun load(context: Context) {
        try {
            GBApplication.acquireDB().use { db ->
                val session = db.daoSession
                val gbDevice = GBDevice(MAC, "Sample watch", "", null, DeviceType.TEST)
                gbDevice.firmwareVersion = "N/A"
                gbDevice.setState(GBDevice.State.INITIALIZED)
                val device = DBHelper.getDevice(gbDevice, session)
                val user = DBHelper.getUser(session)

                val dao = session.baseActivitySummaryDao
                dao.queryBuilder()
                    .where(BaseActivitySummaryDao.Properties.DeviceId.eq(device.id))
                    .buildDelete()
                    .executeDeleteWithoutDetachingEntities()

                val dayStart = java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
                val now = System.currentTimeMillis()

                for (plan in PLANS) {
                    var start = dayStart - TimeUnit.DAYS.toMillis(plan.daysAgo.toLong()) +
                        TimeUnit.HOURS.toMillis(plan.hour.toLong())
                    // Keep today's workout in the past so the board shows it.
                    if (start + TimeUnit.MINUTES.toMillis(plan.minutes.toLong()) > now) {
                        start = now - TimeUnit.MINUTES.toMillis(plan.minutes + 10L)
                    }
                    dao.insert(BaseActivitySummary().apply {
                        name = plan.kind.getLabel(context)
                        startTime = Date(start)
                        endTime = Date(start + TimeUnit.MINUTES.toMillis(plan.minutes.toLong()))
                        activityKind = plan.kind.code
                        deviceId = device.id!!
                        userId = user.id!!
                        if (plan.kind == ActivityKind.STRENGTH_TRAINING) summaryData = strengthSets(plan.daysAgo).toJson()
                        routeSummary(this)?.let { summaryData = it.toJson() }
                    })
                }
            }
            LocalBroadcastManager.getInstance(context)
                .sendBroadcast(Intent(DeviceManager.ACTION_REFRESH_DEVICELIST))
            GB.toast(context, context.getString(R.string.beam_sample_data_loaded), Toast.LENGTH_SHORT, GB.INFO)
        } catch (e: Exception) {
            LOG.error("Failed to load sample data", e)
            GB.toast(context, e.message ?: "Error", Toast.LENGTH_LONG, GB.ERROR, e)
        }
    }
}
