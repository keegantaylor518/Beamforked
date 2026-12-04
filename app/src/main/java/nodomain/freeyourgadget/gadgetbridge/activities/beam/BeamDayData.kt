package nodomain.freeyourgadget.gadgetbridge.activities.beam

import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.activities.HeartRateUtils
import nodomain.freeyourgadget.gadgetbridge.database.DBHandler
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivitySample
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import nodomain.freeyourgadget.gadgetbridge.model.heartratezones.HeartRateZonesUtils
import nodomain.freeyourgadget.gadgetbridge.widgets.impl.HeartRateWidget
import java.text.SimpleDateFormat
import java.util.Locale

private fun letter(day: BeamDay) = SimpleDateFormat("EEEEE", Locale.getDefault()).format(day.startMillis)

/** Seconds a sample stands for: the time to the next one, capped so gaps don't count. */
private fun durations(times: List<Long>, cap: Long = 120): List<Long> =
    times.indices.map { i -> if (i == times.lastIndex) 60L else (times[i + 1] - times[i]).coerceIn(0, cap) }

/** Average values into buckets of [bucket] seconds, so a day draws as a clean line. */
private fun bucketed(points: List<Pair<Long, Int>>, bucket: Long): List<Pair<Long, Float>> =
    points.groupBy { it.first / bucket }
        .toSortedMap()
        .map { (b, ps) -> (b * bucket + bucket / 2) to ps.map { it.second }.average().toFloat() }

// ---------------------------------------------------------------------------------------------
// Heart rate
// ---------------------------------------------------------------------------------------------

object HeartData {
    data class Day(
        val points: List<Pair<Long, Float>>,
        val latest: Int,
        val resting: Int,
        val min: Int,
        val max: Int,
        val avg: Int,
        /** Minutes below zone 1, then zones 1–5. */
        val zoneMinutes: IntArray,
        val zoneFloors: IntArray,
        val weekResting: List<Int>,
        val weekLetters: List<String>,
    )

    fun load(device: GBDevice, day: BeamDay): Day = GBApplication.acquireDbReadOnly().use { db ->
        val samples = samples(db, device, day)
        val utils = HeartRateUtils.getInstance()
        val valid = samples.filter { utils.isValidHeartRateValue(it.heartRate) }
        val rates = valid.map { it.heartRate }

        val maxHr = HeartRateZonesUtils.MAXIMUM_HEART_RATE - ActivityUser().age
        val zones = IntArray(6)
        val secs = durations(valid.map { it.timestamp.toLong() })
        valid.forEachIndexed { i, s -> zones[HeartRateWidget.zoneFor(s.heartRate, maxHr)] += secs[i].toInt() }

        val week = (6 downTo 0).map { day.plusDays(-it) }
        Day(
            points = bucketed(valid.map { it.timestamp.toLong() to it.heartRate }, 5 * 60),
            latest = valid.lastOrNull()?.heartRate ?: 0,
            resting = resting(db, device, day, rates),
            min = rates.minOrNull() ?: 0,
            max = rates.maxOrNull() ?: 0,
            avg = if (rates.isEmpty()) 0 else rates.average().toInt(),
            zoneMinutes = IntArray(6) { zones[it] / 60 },
            zoneFloors = HeartRateWidget.zoneFloors(maxHr),
            weekResting = week.map { d ->
                if (d == day) resting(db, device, day, rates)
                else resting(db, device, d, samples(db, device, d)
                    .filter { utils.isValidHeartRateValue(it.heartRate) }.map { it.heartRate })
            },
            weekLetters = week.map(::letter),
        )
    }

    private fun samples(db: DBHandler, device: GBDevice, day: BeamDay): List<ActivitySample> {
        @Suppress("UNCHECKED_CAST")
        return (device.deviceCoordinator.getSampleProvider(device, db.daoSession)
            ?.getAllActivitySamples(day.startTs, day.endTs) ?: emptyList()) as List<ActivitySample>
    }

    /** The watch's resting value when it reports one, else the day's lowest. */
    private fun resting(db: DBHandler, device: GBDevice, day: BeamDay, rates: List<Int>): Int {
        val reported = runCatching {
            device.deviceCoordinator.getHeartRateRestingSampleProvider(device, db.daoSession)
                ?.getAllSamples(day.startMillis, day.startMillis + 24 * 3600 * 1000L - 1)
                ?.lastOrNull()?.heartRate ?: 0
        }.getOrDefault(0)
        return if (reported > 0) reported else rates.minOrNull() ?: 0
    }
}

// ---------------------------------------------------------------------------------------------
// Body Battery
// ---------------------------------------------------------------------------------------------

object EnergyData {
    data class Day(
        val points: List<Pair<Long, Float>>,
        val latest: Int,
        val high: Int,
        val low: Int,
        val charged: Int,
        val drained: Int,
        val weekRanges: List<Pair<Int, Int>>,
        val weekLetters: List<String>,
    )

    fun load(device: GBDevice, day: BeamDay): Day = GBApplication.acquireDbReadOnly().use { db ->
        val values = values(db, device, day)
        var charged = 0
        var drained = 0
        values.zipWithNext { a, b ->
            val d = b.second - a.second
            if (d > 0) charged += d else drained -= d
        }
        val week = (6 downTo 0).map { day.plusDays(-it) }
        Day(
            points = values.map { it.first to it.second.toFloat() },
            latest = values.lastOrNull()?.second ?: 0,
            high = values.maxOfOrNull { it.second } ?: 0,
            low = values.minOfOrNull { it.second } ?: 0,
            charged = charged,
            drained = drained,
            weekRanges = week.map { d ->
                val v = if (d == day) values else values(db, device, d)
                (v.minOfOrNull { it.second } ?: 0) to (v.maxOfOrNull { it.second } ?: 0)
            },
            weekLetters = week.map(::letter),
        )
    }

    /** (epoch seconds, 0–100) for the day. */
    private fun values(db: DBHandler, device: GBDevice, day: BeamDay): List<Pair<Long, Int>> =
        runCatching {
            device.deviceCoordinator.getBodyEnergySampleProvider(device, db.daoSession)
                ?.getAllSamples(day.startMillis, day.startMillis + 24 * 3600 * 1000L - 1)
                ?.filter { it.energy in 0..100 }
                ?.map { it.timestamp / 1000 to it.energy }
                ?: emptyList()
        }.getOrDefault(emptyList())
}

// ---------------------------------------------------------------------------------------------
// Stress
// ---------------------------------------------------------------------------------------------

object StressDayData {
    data class Day(
        val points: List<Pair<Long, Int>>,
        val avg: Int,
        val max: Int,
        /** Minutes in each level: relaxed, mild, moderate, high. */
        val levelMinutes: IntArray,
        val ranges: IntArray,
        val weekAvg: List<Int>,
        val weekLetters: List<String>,
    ) {
        fun levelOf(value: Int): Int = ranges.indexOfLast { value >= it }.coerceIn(0, 3)
    }

    fun load(device: GBDevice, day: BeamDay): Day = GBApplication.acquireDbReadOnly().use { db ->
        val ranges = device.deviceCoordinator.stressRanges
        val values = values(db, device, day)
        val levels = IntArray(4)
        val secs = durations(values.map { it.first }, cap = 300)
        values.forEachIndexed { i, (_, v) ->
            levels[ranges.indexOfLast { v >= it }.coerceIn(0, 3)] += secs[i].toInt()
        }
        val week = (6 downTo 0).map { day.plusDays(-it) }
        Day(
            points = values,
            avg = if (values.isEmpty()) 0 else values.map { it.second }.average().toInt(),
            max = values.maxOfOrNull { it.second } ?: 0,
            levelMinutes = IntArray(4) { levels[it] / 60 },
            ranges = ranges,
            weekAvg = week.map { d ->
                val v = if (d == day) values else values(db, device, d)
                if (v.isEmpty()) 0 else v.map { it.second }.average().toInt()
            },
            weekLetters = week.map(::letter),
        )
    }

    private fun values(db: DBHandler, device: GBDevice, day: BeamDay): List<Pair<Long, Int>> =
        runCatching {
            device.deviceCoordinator.getStressSampleProvider(device, db.daoSession)
                ?.getAllSamples(day.startMillis, day.startMillis + 24 * 3600 * 1000L - 1)
                ?.filter { it.stress in 1..100 }
                ?.map { it.timestamp / 1000 to it.stress }
                ?: emptyList()
        }.getOrDefault(emptyList())
}
