package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.DashboardFragment
import nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamListItem
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamMessage
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamSpace
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import nodomain.freeyourgadget.gadgetbridge.widgets.GBWidget
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetLayoutStore
import nodomain.freeyourgadget.gadgetbridge.widgets.WidgetRegistry

/**
 * The board's five lines. Tap one, pick what goes there from the stats the paired device records.
 * Not every device has every stat (Body Battery is Garmin's), so this is how a ring or another
 * tracker gets a board that fits it.
 */
class BeamBoardActivity : AbstractGBActivity(), LightNativeScreen {
    private var lines by mutableStateOf(load())
    /** The line being changed, or null on the list of lines. */
    private var picking by mutableStateOf<Int?>(null)

    private fun load(): List<String> = WidgetLayoutStore.load().map { it.typeId }

    private fun choices(): List<GBWidget<*>> {
        val supported = WidgetRegistry.available().ifEmpty { WidgetRegistry.all() }
        val taken = lines.filterIndexed { i, _ -> i != picking }.toSet()
        // A board line is one number: Today and Goals are multi-line panels, so they're left out.
        return supported
            .filter { it.id !in taken && (it is nodomain.freeyourgadget.gadgetbridge.widgets.impl.GaugeWidget<*> || it.id == "workouts") }
            .sortedBy { getString(it.label) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = back()
        })
        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    val slot = picking
                    if (slot == null) {
                        BeamScreen(getString(R.string.beam_board_slots), onBack = ::back) {
                            for (i in 0 until SLOTS) {
                                val id = lines.getOrNull(i)
                                val name = id?.let { WidgetRegistry.byId(it) }?.let { getString(it.label) } ?: "—"
                                BeamListItem(name, { picking = i })
                            }
                            Spacer(Modifier.weight(1f))
                            LightText(
                                getString(R.string.beam_board_slots_hint),
                                LightTextVariant.Copy,
                                Modifier.fillMaxWidth().padding(horizontal = beamInset()),
                                secondary = true,
                            )
                        }
                    } else {
                        BeamScreen(getString(R.string.beam_board_choose), onBack = ::back, scroll = true) {
                            val options = choices()
                            if (options.isEmpty()) BeamMessage(getString(R.string.beam_board_none_left))
                            options.forEach { widget -> BeamListItem(getString(widget.label), { choose(slot, widget.id) }) }
                            Spacer(Modifier.height(BeamSpace.group()))
                        }
                    }
                }
            }
        })
    }

    private fun choose(slot: Int, typeId: String) {
        WidgetLayoutStore.replace(slot, typeId)
        lines = load()
        picking = null
        // The board rebuilds itself when it comes back.
        LocalBroadcastManager.getInstance(this).sendBroadcast(Intent(DashboardFragment.ACTION_CONFIG_CHANGE))
    }

    private fun back() {
        if (picking != null) picking = null else finish()
    }

    private companion object {
        const val SLOTS = 5
    }
}
