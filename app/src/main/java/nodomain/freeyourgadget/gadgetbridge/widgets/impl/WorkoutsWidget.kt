package nodomain.freeyourgadget.gadgetbridge.widgets.impl

import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.workouts.WorkoutListActivity
import nodomain.freeyourgadget.gadgetbridge.impl.GBDevice
import nodomain.freeyourgadget.gadgetbridge.model.ActivityKind
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightMetric
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightBoardBlock
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.widgets.GBWidget
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetActions
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetConfig
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetDataScope

/**
 * The day's recorded workouts: count and total time, with the latest one named.
 * Tapping opens the workout list.
 */
object WorkoutsWidget : GBWidget<WorkoutsWidget.Data> {
    override val id = "workouts"
    override val label = R.string.beam_board_workouts
    override val icon = R.drawable.ic_activity_tracks

    override fun isSupportedBy(device: GBDevice): Boolean =
        device.deviceCoordinator.supportsRecordedActivities(device)

    override suspend fun loadData(scope: WidgetDataScope, config: WidgetConfig): Data {
        val ids = scope.devices.map { scope.dbDeviceId(it) }.filter { it != 0L }
        val workouts = scope.workoutSummaries(ids).sortedBy { it.startTime }
        val minutes = workouts.sumOf { (it.endTime.time - it.startTime.time) / 60_000L }
        val latest = workouts.lastOrNull()?.let { ActivityKind.fromCode(it.activityKind) }
        return Data(workouts.size, minutes, latest)
    }

    override fun createView(inflater: LayoutInflater, parent: ViewGroup): View =
        ComposeView(inflater.context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        }

    override fun bind(view: View, config: WidgetConfig, data: Data) {
        val metric = metric(view.context, data, config.title(view.context, this))
        (view as ComposeView).setContent {
            LightTheme { LightBoardBlock(metric) }
        }
    }

    override fun onClick(view: View, config: WidgetConfig, timestamp: Int) {
        WidgetActions.chooseDevice(view.context, config, this) { device ->
            view.context.startActivity(
                Intent(view.context, nodomain.freeyourgadget.gadgetbridge.activities.beam.BeamWorkoutsActivity::class.java)
                    .putExtra(GBDevice.EXTRA_DEVICE, device)
            )
        }
    }

    private fun metric(context: Context, data: Data, title: String): LightMetric {
        if (data.count == 0) {
            return LightMetric(label = title, value = context.getString(R.string.beam_board_none))
        }
        // "42 MIN WORKOUTS", "1:12 HRS WORKOUTS": number first, unit in the label as on every board line.
        val (time, unit) = if (data.minutes >= 60) {
            "%d:%02d".format(data.minutes / 60, data.minutes % 60) to context.getString(R.string.beam_unit_hrs)
        } else {
            data.minutes.toString() to context.getString(R.string.beam_unit_min)
        }
        val detail = data.latest?.let {
            if (data.count == 1) it.getLabel(context)
            else context.getString(R.string.beam_board_workouts_latest, data.count, it.getLabel(context))
        }
        return LightMetric(label = "$unit ${context.getString(R.string.beam_trained)}", value = time, detail = detail)
    }

    data class Data(val count: Int, val minutes: Long, val latest: ActivityKind?)
}
