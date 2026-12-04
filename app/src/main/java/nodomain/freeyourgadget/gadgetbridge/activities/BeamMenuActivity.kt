package nodomain.freeyourgadget.gadgetbridge.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import nodomain.freeyourgadget.gadgetbridge.activities.beam.BeamWorkoutsActivity
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamListItem
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.lightGridUnitsAsDp
import androidx.compose.ui.platform.ComposeView
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.util.BeamSampleData
import nodomain.freeyourgadget.gadgetbridge.util.GB

/**
 * Beam's one menu. Everything that isn't the board lives here: sync, the watch, the board's
 * contents and settings.
 */
class BeamMenuActivity : AbstractGBActivity(), nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    val watch = GBApplication.app().deviceManager.devices.firstOrNull()
                    val status = when {
                        watch == null -> getString(R.string.beam_no_watch)
                        watch.isConnected -> "${watch.aliasOrName} · ${getString(R.string.beam_status_connected)}"
                        else -> "${watch.aliasOrName} · ${getString(R.string.beam_status_offline)}"
                    }
                    BeamScreen(
                        title = getString(R.string.beam_menu),
                        onBack = { finish() },
                        bottom = {
                            LightText(
                                status,
                                LightTextVariant.Fine,
                                Modifier.fillMaxWidth().height(4f.lightGridUnitsAsDp()).wrapContentHeight(),
                                secondary = true,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        },
                    ) {
                        // LightOS menu: plain uppercase words, nothing else.
                        BeamListItem(getString(R.string.beam_menu_sync), ::sync)
                        BeamListItem(getString(R.string.beam_board_workouts), {
                            startActivity(Intent(this@BeamMenuActivity, BeamWorkoutsActivity::class.java))
                        })
                        BeamListItem(getString(R.string.beam_menu_devices), { finishWith(RESULT_DEVICES) })
                        BeamListItem(getString(R.string.beam_menu_edit_board), {
                            startActivity(Intent(this@BeamMenuActivity, nodomain.freeyourgadget.gadgetbridge.activities.beam.BeamBoardActivity::class.java))
                        })
                        BeamListItem(getString(R.string.action_settings), {
                            startActivity(Intent(this@BeamMenuActivity, LightSettingsActivity::class.java))
                        })
                        if (BuildConfig.DEBUG) {
                            BeamListItem(getString(R.string.beam_menu_sample_data), {
                                BeamSampleData.load(this@BeamMenuActivity)
                                finishWith(RESULT_REFRESH)
                            })
                        }
                    }
                }
            }
        })
    }

    private fun sync() {
        val devices = GBApplication.app().deviceManager.devices.filter { it.isInitialized }
        if (devices.isEmpty()) {
            GB.toast(this, getString(R.string.info_no_devices_connected), Toast.LENGTH_LONG, GB.WARN)
            return
        }
        GBApplication.deviceService().onFetchRecordedData(RecordedDataTypes.TYPE_SYNC)
        finish()
    }

    private fun finishWith(result: Int) {
        setResult(result)
        finish()
    }

    companion object {
        const val RESULT_DEVICES = RESULT_FIRST_USER + 1
        const val RESULT_REFRESH = RESULT_FIRST_USER + 2
    }
}
