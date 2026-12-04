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
import java.util.concurrent.TimeUnit

/**
 * Debug-build helper so the board can be tried without a watch, e.g. in the emulator.
 *
 * Adds Gadgetbridge's test device, which generates sleep, heart rate, stress and Body Battery
 * samples on the fly, plus two weeks of stored workouts (the test device has none of its own).
 */
object BeamSampleData {
    private val LOG = LoggerFactory.getLogger(BeamSampleData::class.java)
    private const val MAC = "BE:AA:00:00:00:01"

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
