package nodomain.freeyourgadget.gadgetbridge.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.model.RecordedDataTypes
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightScrollContainer
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarBackAction
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarCenter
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
                    Column(Modifier) {
                        LightTopBar(
                            leftAction = LightTopBarBackAction(getString(R.string.beam_board)) { finish() },
                            center = LightTopBarCenter.Text(getString(R.string.beam_menu)),
                        )
                        LightScrollContainer(Modifier.weight(1f)) {
                            LightRow(
                                getString(R.string.beam_menu_sync),
                                getString(R.string.beam_menu_sync_detail),
                                onClick = ::sync,
                            )
                            LightRow(
                                getString(R.string.beam_menu_devices),
                                getString(R.string.beam_menu_devices_detail),
                                onClick = { finishWith(RESULT_DEVICES) },
                            )
                            LightRow(
                                getString(R.string.beam_menu_edit_board),
                                getString(R.string.beam_menu_edit_board_detail),
                                onClick = {
                                    startActivity(Intent(this@BeamMenuActivity, DashboardPreferencesActivity::class.java))
                                },
                            )
                            LightRow(
                                getString(R.string.action_settings),
                                onClick = {
                                    startActivity(Intent(this@BeamMenuActivity, LightSettingsActivity::class.java))
                                },
                            )
                            if (BuildConfig.DEBUG) {
                                LightRow(
                                    getString(R.string.beam_menu_sample_data),
                                    getString(R.string.beam_menu_sample_data_detail),
                                    onClick = {
                                        BeamSampleData.load(this@BeamMenuActivity)
                                        finishWith(RESULT_REFRESH)
                                    },
                                )
                            }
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
