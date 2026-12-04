package nodomain.freeyourgadget.gadgetbridge.activities.dashboard

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import nodomain.freeyourgadget.gadgetbridge.R
import androidx.compose.ui.platform.ViewCompositionStrategy
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamBottomBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarAction
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarCenter

class DashboardLightHeaderState(
    date: String,
    canGoForward: Boolean,
) {
    var date by mutableStateOf(date)
    var canGoForward by mutableStateOf(canGoForward)
}

object DashboardLightHeader {
    @JvmStatic
    fun bind(
        view: ComposeView,
        state: DashboardLightHeaderState,
        onPreviousDay: () -> Unit,
        onNextDay: () -> Unit,
        onCalendar: () -> Unit,
    ) {
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        view.setContent {
            DashboardLightHeaderContent(state, onPreviousDay, onNextDay, onCalendar)
        }
    }
}

@Composable
private fun DashboardLightHeaderContent(
    state: DashboardLightHeaderState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onCalendar: () -> Unit,
) {
    LightTheme {
        BeamBottomBar(
            label = state.date,
            onLabel = onCalendar,
            onPrevious = onPreviousDay,
            onNext = onNextDay,
            nextEnabled = state.canGoForward,
        )
    }
}
