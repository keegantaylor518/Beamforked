package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Intent
import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamBottomBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarAction
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.dashboard.DashboardCalendarActivity
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightDateStepper
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightThemeTokens
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarBackAction
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarCenter
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightClickable
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Pick a day for the board: one month at a time, ‹ › to change month, today outlined, the
 * selected day filled. Future days can't be picked. Same result contract as Gadgetbridge's
 * calendar, so the board doesn't need to know which one opened.
 */
class BeamCalendarActivity : AbstractGBActivity(), nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen {
    private var month by mutableStateOf(monthStart(System.currentTimeMillis()))
    private var selected = BeamDay.today()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        val ts = intent.getLongExtra(DashboardCalendarActivity.EXTRA_TIMESTAMP, 0)
        if (ts > 0) {
            selected = BeamDay.of(ts)
            month = monthStart(ts)
        }
        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    val thisMonth = monthStart(System.currentTimeMillis())
                    BeamScreen(
                        title = getString(R.string.menuitem_calendar),
                        onBack = { finish() },
                        corner = LightTopBarAction(getString(R.string.beam_today), onClick = { choose(BeamDay.today()) }),
                        bottom = {
                            BeamBottomBar(
                                label = SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(month),
                                onPrevious = { month = shiftMonth(month, -1) },
                                onNext = { month = shiftMonth(month, 1) },
                                nextEnabled = month < thisMonth,
                            )
                        },
                    ) { MonthGrid() }
                }
            }
        })
    }

    @androidx.compose.runtime.Composable
    private fun androidx.compose.foundation.layout.ColumnScope.MonthGrid() {
        val cal = Calendar.getInstance()
        val firstDow = cal.firstDayOfWeek
        val letters = DateFormatSymbols.getInstance().shortWeekdays
        val today = BeamDay.today()
        // Weeks share the height between the bars, so the month fills the screen.
        Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = beamInset())) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                for (i in 0 until 7) {
                    val dow = (firstDow - 1 + i) % 7 + 1
                    LightText(
                        letters[dow].take(1).uppercase(),
                        LightTextVariant.Caps,
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            cal.timeInMillis = month
            val lead = (cal.get(Calendar.DAY_OF_WEEK) - firstDow + 7) % 7
            val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val cells = lead + days
            for (week in 0 until (cells + 6) / 7) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    for (col in 0 until 7) {
                        val n = week * 7 + col - lead + 1
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            if (n in 1..days) {
                                val day = BeamDay.of(Calendar.getInstance().apply {
                                    timeInMillis = month
                                    set(Calendar.DAY_OF_MONTH, n)
                                }.timeInMillis)
                                val future = day.startMillis > today.startMillis
                                val isSelected = day == selected
                                val content = LightThemeTokens.colors.content
                                Box(
                                    Modifier.fillMaxSize().padding(3.dp)
                                        .then(if (isSelected) Modifier.background(content) else Modifier)
                                        .then(if (day == today && !isSelected) Modifier.border(1.dp, content) else Modifier)
                                        .lightClickable(enabled = !future) { choose(day) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    LightText(
                                        "$n",
                                        LightTextVariant.Copy,
                                        secondary = future,
                                        textAlign = TextAlign.Center,
                                        color = if (isSelected) LightThemeTokens.colors.background else null,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun choose(day: BeamDay) {
        setResult(RESULT_OK, Intent().putExtra(DashboardCalendarActivity.EXTRA_TIMESTAMP, day.startMillis + 12 * 3600 * 1000L))
        finish()
    }

    private fun monthStart(millis: Long) = Calendar.getInstance().apply {
        timeInMillis = millis
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun shiftMonth(millis: Long, by: Int) = Calendar.getInstance().apply {
        timeInMillis = millis
        add(Calendar.MONTH, by)
    }.timeInMillis
}
