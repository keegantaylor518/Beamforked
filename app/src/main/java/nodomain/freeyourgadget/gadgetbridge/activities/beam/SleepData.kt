package nodomain.freeyourgadget.gadgetbridge.activities.beam

import androidx.annotation.StringRes
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.HeartRateUtils
import nodomain.freeyourgadget.gadgetbridge.activities.charts.SleepAnalysis
import nodomain.freeyourgadget.gadgetbridge.database.DBHandler
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Loads a night of sleep the same way Gadgetbridge's sleep chart does: the night belonging to a
 * day runs from 18:00 the evening before to 18:00 that day, split into sessions by SleepAnalysis.
 */
object SleepData {
    enum class Stage(@StringRes val label: Int) {
        AWAKE(R.string.beam_stage_awake),
        REM(R.string.beam_stage_rem),
        LIGHT(R.string.beam_stage_light),
        DEEP(R.string.beam_stage_deep),
    }

    data class Segment(val start: Long, val end: Long, val stage: Stage)

    data class Night(
        val start: Date?,
        val end: Date?,
        val deep: Long,
        val light: Long,
        val rem: Long,
        val awake: Long,
        val score: Int,
        val segments: List<Segment>,
        val hrAvg: Int,
        val hrMin: Int,
        val hrMax: Int,
        val dayLetter: String,
    ) {
        val asleepSeconds: Long get() = deep + light + rem
        val hasSleep: Boolean get() = start != null && end != null && asleepSeconds > 0

        fun seconds(stage: Stage) = when (stage) {
            Stage.AWAKE -> awake
            Stage.REM -> rem
            Stage.LIGHT -> light
            Stage.DEEP -> deep
        }
    }

    data class Screen(val night: Night, val week: List<Night>)

    fun load(device: GBDevice, day: BeamDay): Screen =
        GBApplication.acquireDbReadOnly().use { db ->
            val night = night(db, device, day, detailed = true)
            val week = (6 downTo 1).map { night(db, device, day.plusDays(-it), detailed = false) } + night
            Screen(night, week)
        }

    private fun night(db: DBHandler, device: GBDevice, day: BeamDay, detailed: Boolean): Night {
        val letter = SimpleDateFormat("EEEEE", Locale.getDefault()).format(day.startMillis)
        val windowEnd = Calendar.getInstance().apply {
            timeInMillis = day.startMillis
            set(Calendar.HOUR_OF_DAY, 18)
        }.timeInMillis / 1000
        val windowStart = windowEnd - 24 * 3600

        val coordinator = device.deviceCoordinator
        val provider = coordinator.getSampleProvider(device, db.daoSession)
        @Suppress("UNCHECKED_CAST")
        val samples = (provider?.getAllActivitySamples(windowStart.toInt(), windowEnd.toInt()) ?: emptyList())
            as List<ActivitySample>
        val sessions = SleepAnalysis().calculateSleepSessions(samples)
        if (sessions.isEmpty()) {
            return Night(null, null, 0, 0, 0, 0, 0, emptyList(), 0, 0, 0, letter)
        }

        val start = sessions.first().sleepStart
        val end = sessions.last().sleepEnd
        val deep = sessions.sumOf { it.deepSleepDuration }
        val light = sessions.sumOf { it.lightSleepDuration }
        val rem = sessions.sumOf { it.remSleepDuration }
        val awake = sessions.sumOf { it.awakeSleepDuration }
        if (!detailed) {
            return Night(start, end, deep, light, rem, awake, 0, emptyList(), 0, 0, 0, letter)
        }

        val from = start.time / 1000
        val to = end.time / 1000
        val inNight = samples.filter { it.timestamp in from..to }

        // Merge consecutive samples of the same stage into segments.
        val segments = ArrayList<Segment>()
        var current: Stage? = null
        var segStart = 0L
        for ((i, s) in inNight.withIndex()) {
            val stage = stageOf(s.kind)
            if (stage != current) {
                current?.let { segments.add(Segment(segStart, s.timestamp.toLong(), it)) }
                current = stage
                segStart = s.timestamp.toLong()
            }
            if (i == inNight.lastIndex) {
                current?.let { segments.add(Segment(segStart, to, it)) }
            }
        }

        val hrUtils = HeartRateUtils.getInstance()
        val rates = inNight.filter { ActivityKind.isSleep(it.kind) && hrUtils.isValidHeartRateValue(it.heartRate) }
            .map { it.heartRate }

        val score = runCatching {
            coordinator.getSleepScoreProvider(device, db.daoSession)
                ?.getAllSamples(windowStart * 1000L, windowEnd * 1000L)
                ?.lastOrNull()?.sleepScore ?: 0
        }.getOrDefault(0)

        return Night(
            start, end, deep, light, rem, awake, score, segments,
            if (rates.isEmpty()) 0 else rates.average().toInt(),
            rates.minOrNull() ?: 0,
            rates.maxOrNull() ?: 0,
            letter,
        )
    }

    private fun stageOf(kind: ActivityKind): Stage? = when (kind) {
        ActivityKind.DEEP_SLEEP -> Stage.DEEP
        ActivityKind.LIGHT_SLEEP -> Stage.LIGHT
        ActivityKind.REM_SLEEP -> Stage.REM
        ActivityKind.AWAKE_SLEEP -> Stage.AWAKE
        else -> null
    }
}
