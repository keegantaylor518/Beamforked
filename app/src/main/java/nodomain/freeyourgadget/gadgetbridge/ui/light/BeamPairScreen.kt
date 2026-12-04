package nodomain.freeyourgadget.gadgetbridge.ui.light

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import nodomain.freeyourgadget.gadgetbridge.R
import java.util.function.IntConsumer

/**
 * Beam's pairing screen, drawn over Gadgetbridge's discovery logic: the activity keeps scanning
 * and bonding, and pushes what it finds here. Devices are a plain two-line list (name; kind and
 * signal); the bottom bar is the one action (SCAN / STOP, or PAIR IN LIGHTOS on a Light Phone).
 */
class BeamPairUi private constructor() {
    data class Candidate(val name: String, val detail: String, val supported: Boolean)

    private var scanning by mutableStateOf(false)
    private var actionLabel by mutableStateOf("")
    private var actionEnabled by mutableStateOf(true)
    private var candidates by mutableStateOf<List<Candidate>>(emptyList())
    private var hint by mutableStateOf<String?>(null)

    fun update(scanning: Boolean, actionLabel: String, actionEnabled: Boolean, candidates: List<Candidate>, hint: String?) {
        this.scanning = scanning
        this.actionLabel = actionLabel
        this.actionEnabled = actionEnabled
        this.candidates = candidates
        this.hint = hint
    }

    companion object {
        @JvmStatic
        fun bind(
            view: ComposeView,
            onBack: Runnable,
            onAction: Runnable,
            onPick: IntConsumer,
        ): BeamPairUi {
            val ui = BeamPairUi()
            view.setContent {
                LightTheme {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    BeamScreen(
                        title = context.getString(R.string.beam_pair_watch),
                        onBack = onBack::run,
                        scroll = true,
                        bottom = {
                            BeamBottomBar(
                                label = ui.actionLabel,
                                onLabel = if (ui.actionEnabled) onAction::run else null,
                            )
                        },
                    ) {
                        if (ui.candidates.isEmpty()) {
                            BeamMessage(
                                context.getString(if (ui.scanning) R.string.beam_pair_looking else R.string.beam_pair_none),
                            )
                        }
                        ui.candidates.forEachIndexed { i, c ->
                            BeamTwoLineItem(
                                c.name,
                                if (c.supported) c.detail else context.getString(R.string.beam_pair_unsupported),
                                { onPick.accept(i) },
                            )
                        }
                        ui.hint?.let {
                            Spacer(Modifier.height(BeamSpace.group()))
                            LightText(
                                it,
                                LightTextVariant.Copy,
                                Modifier.fillMaxWidth().padding(horizontal = beamInset()),
                                secondary = true,
                            )
                        }
                    }
                }
            }
            return ui
        }
    }
}
