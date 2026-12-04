package nodomain.freeyourgadget.gadgetbridge.activities.beam

import android.content.Intent
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.AbstractGBActivity
import nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen
import nodomain.freeyourgadget.gadgetbridge.activities.discovery.DiscoveryActivityV2
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamBottomBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamSpace
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import nodomain.freeyourgadget.gadgetbridge.util.PermissionsUtils

/**
 * First run: one screen that says what Beam does and asks for Bluetooth, then straight to
 * pairing. Replaces Gadgetbridge's welcome slides.
 */
class BeamWelcomeActivity : AbstractGBActivity(), LightNativeScreen {
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        done()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        setContentView(ComposeView(this).apply {
            setContent {
                LightTheme {
                    BeamScreen(
                        title = getString(R.string.app_name),
                        onBack = null,
                        bottom = { BeamBottomBar(getString(R.string.beam_welcome_continue), onLabel = ::askForBluetooth) },
                    ) {
                        Spacer(Modifier.weight(1f))
                        Column(
                            Modifier.fillMaxWidth().padding(horizontal = beamInset()),
                            verticalArrangement = Arrangement.spacedBy(BeamSpace.group()),
                        ) {
                            LightText(getString(R.string.beam_welcome_title), LightTextVariant.ListNumber)
                            LightText(getString(R.string.beam_welcome_body), LightTextVariant.Copy)
                            LightText(getString(R.string.beam_welcome_bluetooth), LightTextVariant.Copy, secondary = true)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        })
    }

    private fun askForBluetooth() {
        val needed = PermissionsUtils.getRequiredPermissionsList(this)
            .map { it.permission() }
            .filter { !PermissionsUtils.checkPermission(this, it) }
        if (needed.isEmpty()) done() else permissions.launch(needed.toTypedArray())
    }

    private fun done() {
        GBApplication.getPrefs().preferences.edit().putBoolean("first_run", false).apply()
        if (GBApplication.app().deviceManager.devices.isEmpty()) {
            startActivity(Intent(this, DiscoveryActivityV2::class.java))
        }
        finish()
    }

    @Deprecated("First run can't be skipped with back")
    override fun onBackPressed() {
        moveTaskToBack(true)
    }
}
