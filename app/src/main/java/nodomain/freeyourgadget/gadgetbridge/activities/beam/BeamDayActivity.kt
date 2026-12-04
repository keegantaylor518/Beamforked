package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.draw.alpha
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamBottomBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarAction
import nodomain.freeyourgadget.gadgetbridge.util.kotlin.getParcelableCompat
import org.slf4j.LoggerFactory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** One calendar day, local time. */
data class BeamDay(val startMillis: Long) {
    val startTs: Int get() = (startMillis / 1000).toInt()
    val endTs: Int get() = startTs + 24 * 3600 - 1
    val isToday: Boolean get() = startMillis == today().startMillis

    fun plusDays(n: Int) = BeamDay(Calendar.getInstance().apply {
        timeInMillis = startMillis
        add(Calendar.DAY_OF_MONTH, n)
    }.timeInMillis)

    fun label(context: Context): String = when {
        isToday -> context.getString(R.string.beam_today)
        this == today().plusDays(-1) -> context.getString(R.string.beam_yesterday)
        else -> SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(startMillis)
    }

    companion object {
        fun today() = of(System.currentTimeMillis())

        fun of(millis: Long) = BeamDay(Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis)
    }
}

/**
 * Every WEEK view's figures, in one order: "7:31 avg", "8:42 high", "6:05 low", "6 days recorded".
 * [low]/[high] override the extremes where they come from another series (Body Battery's ranges).
 */
fun weekFigures(
    context: Context,
    values: List<Float>,
    format: (Float) -> String,
    low: Float? = null,
    high: Float? = null,
): List<String> {
    if (values.isEmpty()) return emptyList()
    return listOf(
        context.getString(R.string.beam_stat_avg_s, format(values.average().toFloat())),
        context.getString(R.string.beam_stat_high_s, format(high ?: values.max())),
        context.getString(R.string.beam_stat_low_s, format(low ?: values.min())),
        context.getString(R.string.beam_stat_days_s, values.size),
    )
}

/**
 * The day last looked at on a detail screen, so the board can follow it when you come back.
 * Taken (and cleared) by the board on resume.
 */
object BeamSelectedDay {
    @Volatile var startMillis: Long? = null

    fun take(): Long? = startMillis.also { startMillis = null }
}

/**
 * Shared frame for Beam's detail screens: back and title on top, the next view's name in the
 * corner (DAY ⇄ WEEK), ‹ day › in the bottom bar, and content loaded off the main thread.
 * Content is laid out to fill the screen, not scroll: hero at the top, the graphic stretching
 * through the middle, figures at the bottom.
 */
abstract class BeamDayActivity<T : Any> : AbstractGBActivity(), nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen {
    protected lateinit var device: GBDevice
    private var day by mutableStateOf(BeamDay.today())
    private var data by mutableStateOf<T?>(null)
    /** The day [data] belongs to; differs from [day] while the next day loads. */
    private var loadedDay by mutableStateOf<BeamDay?>(null)
    private var view by mutableStateOf(0)
    private var error by mutableStateOf(false)
    private var job: Job? = null

    // Tapping the day in the bottom bar opens the calendar, as on the board.
    private val calendar = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val millis = result.data?.getLongExtra(nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardCalendarActivity.EXTRA_TIMESTAMP, 0) ?: 0
        if (result.resultCode == RESULT_OK && millis > 0) select(BeamDay.of(millis))
    }

    private fun openCalendar() {
        calendar.launch(
            Intent(this, BeamCalendarActivity::class.java)
                .putExtra(nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardCalendarActivity.EXTRA_TIMESTAMP, day.startMillis + 12 * 3600 * 1000L),
        )
    }

    @StringRes
    protected abstract fun titleRes(): Int

    /** Runs on a background thread. */
    protected abstract fun load(day: BeamDay): T

    protected open fun dayTitle(day: BeamDay): String = day.label(this)

    /** How far ‹ › move: a day, or a week on screens that only show weeks. */
    protected open fun stepDays(): Int = 1

    /** The views the corner word cycles through; index 0 is the day itself. */
    protected open fun views(): List<Int> = listOf(R.string.beam_view_day, R.string.beam_view_week)

    /** Lay out [data] for [view], an index into [views]. Use BeamFill for the part that stretches. */
    @Composable
    protected abstract fun ColumnScope.Content(data: T, view: Int)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        val fromIntent = intent.getParcelableCompat<GBDevice>(GBDevice.EXTRA_DEVICE)
        val found = fromIntent ?: GBApplication.app().deviceManager.devices.firstOrNull()
        if (found == null) {
            finish()
            return
        }
        device = found
        val ts = intent.getIntExtra(EXTRA_TIMESTAMP, 0)
        if (ts > 0) day = BeamDay.of(ts * 1000L)

        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    val names = views()
                    val next = names[(view + 1) % names.size]
                    BeamScreen(
                        title = getString(titleRes()),
                        onBack = { finish() },
                        corner = if (names.size > 1) LightTopBarAction(
                            label = getString(next),
                            onClick = { view = (view + 1) % names.size },
                        ) else null,
                        bottom = {
                            BeamBottomBar(
                                label = dayTitle(day),
                                onLabel = ::openCalendar,
                                onPrevious = { select(day.plusDays(-stepDays())) },
                                onNext = { select(minOf(day.plusDays(stepDays()), BeamDay.today(), compareBy { it.startMillis })) },
                                nextEnabled = !day.isToday,
                            )
                        },
                    ) {
                        val current = data
                        when {
                            error -> BeamMessage(getString(R.string.beam_load_error))
                            current == null -> BeamMessage(getString(R.string.beam_loading))
                            // While the next day loads, the last one stays, dimmed, so the label
                            // and the numbers never disagree at full brightness.
                            else -> androidx.compose.foundation.layout.Column(
                                androidx.compose.ui.Modifier.weight(1f).fillMaxWidth()
                                    .alpha(if (loadedDay == day) 1f else 0.3f),
                            ) { Content(current, view) }
                        }
                    }
                }
            }
        })
        select(day)
    }

    private fun select(newDay: BeamDay) {
        if (newDay.startMillis > BeamDay.today().startMillis) return
        day = newDay
        BeamSelectedDay.startMillis = newDay.startMillis
        // The previous day stays on screen until the new one is ready: no "Loading…" flash.
        error = false
        job?.cancel()
        job = lifecycleScope.launch {
            try {
                data = withContext(Dispatchers.IO) { load(newDay) }
                loadedDay = newDay
            } catch (e: Exception) {
                LOG.error("Failed to load {}", javaClass.simpleName, e)
                error = true
            }
        }
    }

    companion object {
        private val LOG = LoggerFactory.getLogger(BeamDayActivity::class.java)
        const val EXTRA_TIMESTAMP = "beam_timestamp"

        fun intent(context: Context, cls: Class<*>, device: GBDevice?, timestamp: Int): Intent =
            Intent(context, cls)
                .putExtra(GBDevice.EXTRA_DEVICE, device)
                .putExtra(EXTRA_TIMESTAMP, timestamp)
    }
}
