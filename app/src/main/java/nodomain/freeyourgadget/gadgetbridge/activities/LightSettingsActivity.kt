package nodomain.freeyourgadget.gadgetbridge.activities

import androidx.compose.ui.text.input.KeyboardType
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightGroupLabel
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightHeadline
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRule
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightStatRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextInput
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding

import android.content.Intent
import android.os.Bundle
import android.app.Activity
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ComposeView
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.DashboardPreferencesActivity
import nodomain.freeyourgadget.gadgetbridge.activities.NotificationManagementActivity
import nodomain.freeyourgadget.gadgetbridge.util.PermissionsUtils
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightSwitchRow
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightScrollContainer
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarAction
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarBackAction
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTopBarCenter

class LightSettingsActivity : AbstractGBActivity(), nodomain.freeyourgadget.gadgetbridge.activities.LightNativeScreen {
    private var destination by mutableStateOf(Destination.Home)
    private var notificationAccess by mutableStateOf(false)
    private var preferenceRefreshToken by mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        supportActionBar?.hide()
        updateNotificationAccess()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (destination == Destination.Home) finish() else destination = Destination.Home
            }
        })
        setContentView(ComposeView(this).apply {
            setContent {
            LightTheme {
                when (val current = destination) {
                    Destination.Home -> SettingsHome(
                        onBack = { finish() },
                        onUnits = { destination = Destination.Units },
                        onProfile = { destination = Destination.Profile },
                        onAbout = { destination = Destination.About },
                        onLegacy = ::openLegacy,
                    )
                    Destination.Profile -> ProfileSettings(onBack = { destination = Destination.Home })
                    Destination.About -> AboutBeam(onBack = { destination = Destination.Home })
                    Destination.Units -> UnitsSettings(
                        onBack = { destination = Destination.Home },
                    )
                    Destination.Notifications -> NotificationsSettings(
                        onBack = { destination = Destination.Home },
                        onLegacy = ::openLegacy,
                        listenerEnabled = notificationAccess,
                        refreshToken = preferenceRefreshToken,
                    )
                }
            }
            }
        })
    }

    override fun onResume() {
        super.onResume()
        updateNotificationAccess()
    }

    private fun updateNotificationAccess() {
        notificationAccess = PermissionsUtils.checkPermission(
            this,
            PermissionsUtils.CUSTOM_PERM_NOTIFICATION_LISTENER,
        )
        preferenceRefreshToken++
    }

    private fun openLegacy(screenKey: String) {
        startActivity(Intent(this, SettingsActivity::class.java).apply {
            putExtra(AbstractSettingsActivityV2.EXTRA_PREF_SCREEN, screenKey)
        })
    }

    private enum class Destination { Home, Units, Notifications, Profile, About }
}

/**
 * Beam's settings: only what changes what the board shows. Gadgetbridge's notification,
 * interface and integration settings are left out on purpose.
 */
@Composable
private fun SettingsHome(
    onBack: () -> Unit,
    onUnits: () -> Unit,
    onProfile: () -> Unit,
    onAbout: () -> Unit,
    onLegacy: (String) -> Unit,
) {
    val context = LocalContext.current
    SettingsScaffold(context.getString(R.string.action_settings), onBack) {
        LightGroupLabel(context.getString(R.string.beam_settings_you))
        LightRow(context.getString(R.string.beam_profile), context.getString(R.string.beam_profile_detail), onClick = onProfile)
        LightRow(context.getString(R.string.pref_title_unit_system), context.getString(R.string.light_settings_units_summary), onClick = onUnits)
        LightGroupLabel(context.getString(R.string.beam_board))
        LightRow(context.getString(R.string.beam_menu_edit_board), context.getString(R.string.beam_menu_edit_board_detail), onClick = {
            context.startActivity(Intent(context, DashboardPreferencesActivity::class.java))
        })
        LightGroupLabel(context.getString(R.string.beam_settings_data))
        LightRow(context.getString(R.string.beam_data), context.getString(R.string.beam_data_detail), onClick = {
            context.startActivity(Intent(context, DataManagementActivity::class.java))
        })
        LightRow(context.getString(R.string.pref_header_datetime), onClick = { onLegacy("pref_key_datetime") })
        LightGroupLabel(context.getString(R.string.app_name))
        LightRow(context.getString(R.string.beam_about), onClick = onAbout)
    }
}

/** Age, height, weight and sleep goal: what heart-rate zones, calories and goals are based on. */
@Composable
private fun ProfileSettings(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = GBApplication.getPrefs().preferences
    fun read(key: String, default: String) = runCatching { prefs.getString(key, default) }.getOrNull()
        ?: runCatching { prefs.getInt(key, default.toInt()).toString() }.getOrDefault(default)
    var birth by remember { mutableStateOf(read(ActivityUser.PREF_USER_DATE_OF_BIRTH, "")) }
    var height by remember { mutableStateOf(read(ActivityUser.PREF_USER_HEIGHT_CM, "")) }
    var weight by remember { mutableStateOf(read(ActivityUser.PREF_USER_WEIGHT_KG, "")) }
    var sleep by remember { mutableStateOf(read(ActivityUser.PREF_USER_SLEEP_DURATION_MINUTES, "480")) }
    fun save(key: String, value: String, valid: Boolean) {
        if (valid) prefs.edit().remove(key).putString(key, value).apply()
    }
    SettingsScaffold(context.getString(R.string.beam_profile), onBack) {
        LightText(
            context.getString(R.string.beam_profile_why),
            LightTextVariant.Detail,
            Modifier.padding(horizontal = beamInset()).padding(top = 12.dp),
            secondary = true,
        )
        LightGroupLabel(context.getString(R.string.beam_birth_date))
        LightTextInput(birth, {
            birth = it
            save(ActivityUser.PREF_USER_DATE_OF_BIRTH, it, runCatching { java.time.LocalDate.parse(it) }.isSuccess)
        }, "YYYY-MM-DD")
        LightRule()
        LightGroupLabel(context.getString(R.string.beam_height_cm))
        LightTextInput(height, {
            height = it
            save(ActivityUser.PREF_USER_HEIGHT_CM, it, it.toIntOrNull()?.let { v -> v in 50..250 } == true)
        }, "175", keyboardType = KeyboardType.Number)
        LightRule()
        LightGroupLabel(context.getString(R.string.beam_weight_kg))
        LightTextInput(weight, {
            weight = it
            save(ActivityUser.PREF_USER_WEIGHT_KG, it, it.toIntOrNull()?.let { v -> v in 20..300 } == true)
        }, "70", keyboardType = KeyboardType.Number)
        LightRule()
        LightGroupLabel(context.getString(R.string.beam_sleep_goal_min))
        LightTextInput(sleep, {
            sleep = it
            save(ActivityUser.PREF_USER_SLEEP_DURATION_MINUTES, it, it.toIntOrNull()?.let { v -> v in 60..900 } == true)
        }, "480", keyboardType = KeyboardType.Number)
        LightRule()
    }
}

@Composable
private fun AboutBeam(onBack: () -> Unit) {
    val context = LocalContext.current
    SettingsScaffold(context.getString(R.string.beam_about), onBack) {
        LightHeadline(context.getString(R.string.app_name), "${context.getString(R.string.beam_version)} ${BuildConfig.VERSION_NAME}")
        LightText(
            context.getString(R.string.beam_about_text),
            LightTextVariant.Copy,
            Modifier.padding(horizontal = beamInset()).padding(vertical = 8.dp),
        )
        LightGroupLabel(context.getString(R.string.beam_built_on))
        LightStatRow("Gadgetbridge", "AGPL-3.0")
        LightStatRow("Gadgetbridge Light", "AGPL-3.0")
        LightRow(context.getString(R.string.beam_source), "github.com/keegantaylor518/beamforked", onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/keegantaylor518/beamforked")))
        })
    }
}

@Composable
private fun NotificationsSettings(
    onBack: () -> Unit,
    onLegacy: (String) -> Unit,
    listenerEnabled: Boolean,
    refreshToken: Int,
) {
    val context = LocalContext.current
    val preferences = GBApplication.getPrefs().preferences
    var screenOn by remember(refreshToken) { mutableStateOf(preferences.getBoolean("notifications_generic_whenscreenon", false)) }
    var lowPriority by remember(refreshToken) { mutableStateOf(preferences.getBoolean("notifications_ignore_low_priority", true)) }
    var workProfile by remember(refreshToken) { mutableStateOf(preferences.getBoolean("notifications_ignore_work_profile", false)) }
    SettingsScaffold(context.getString(R.string.pref_header_notifications), onBack) {
        LightRow(
            title = context.getString(R.string.light_notification_access),
            detail = if (listenerEnabled) context.getString(R.string.on) else context.getString(R.string.off),
            onClick = {
                (context as? Activity)?.let {
                    PermissionsUtils.requestPermission(it, PermissionsUtils.CUSTOM_PERM_NOTIFICATION_LISTENER)
                }
            },
        )
        LightSwitchRow(
            title = context.getString(R.string.light_notifications_when_screen_on),
            checked = screenOn,
            onCheckedChange = { checked ->
                screenOn = checked
                saveBoolean("notifications_generic_whenscreenon", checked)
            },
        )
        LightSwitchRow(
            title = context.getString(R.string.pref_title_notifications_ignore_low_priority),
            checked = lowPriority,
            onCheckedChange = { checked ->
                lowPriority = checked
                saveBoolean("notifications_ignore_low_priority", checked)
            },
        )
        LightSwitchRow(
            title = context.getString(R.string.pref_title_notifications_ignore_work_profile),
            checked = workProfile,
            onCheckedChange = { checked ->
                workProfile = checked
                saveBoolean("notifications_ignore_work_profile", checked)
            },
        )
        LightRow(context.getString(R.string.pref_applications_settings), context.getString(R.string.light_notifications_applications_summary), onClick = {
            context.startActivity(Intent(context, AppBlacklistActivity::class.java))
        })
        LightRow(context.getString(R.string.advanced_settings), context.getString(R.string.light_notifications_advanced_summary), onClick = {
            context.startActivity(Intent(context, NotificationManagementActivity::class.java))
        })
    }
}

@Composable
private fun UnitsSettings(onBack: () -> Unit) {
    val context = LocalContext.current
    val preferences = GBApplication.getPrefs().preferences
    var distance by remember { mutableStateOf(preferences.getString("unit_distance", "metric") ?: "metric") }
    var temperature by remember { mutableStateOf(preferences.getString("unit_temperature", "celsius") ?: "celsius") }
    var weight by remember { mutableStateOf(preferences.getString("unit_weight", "kilogram") ?: "kilogram") }
    var nautical by remember { mutableStateOf(preferences.getBoolean("units_nautical", true)) }

    SettingsScaffold(context.getString(R.string.pref_title_unit_system), onBack) {
        UnitChoice(
            title = context.getString(R.string.pref_title_unit_distance),
            selected = distance,
            entries = context.resources.getStringArray(R.array.pref_entries_unit_system),
            values = context.resources.getStringArray(R.array.pref_values_unit_system),
            onSelected = { value -> distance = value; saveUnit("unit_distance", value) },
        )
        UnitChoice(
            title = context.getString(R.string.pref_title_unit_temperature),
            selected = temperature,
            entries = context.resources.getStringArray(R.array.temperature_scales),
            values = context.resources.getStringArray(R.array.temperature_scales_values),
            onSelected = { value -> temperature = value; saveUnit("unit_temperature", value) },
        )
        UnitChoice(
            title = context.getString(R.string.pref_title_unit_weight),
            selected = weight,
            entries = context.resources.getStringArray(R.array.weight_scale_units),
            values = context.resources.getStringArray(R.array.weight_scale_values),
            onSelected = { value -> weight = value; saveUnit("unit_weight", value) },
        )
        LightSwitchRow(
            title = context.getString(R.string.pref_title_nautical_units),
            checked = nautical,
            onCheckedChange = { checked ->
                nautical = checked
                saveBoolean("units_nautical", checked)
            },
        )
    }
}

@Composable
private fun UnitChoice(
    title: String,
    selected: String,
    entries: Array<String>,
    values: Array<String>,
    onSelected: (String) -> Unit,
) {
    val context = LocalContext.current
    LightText(title, LightTextVariant.Detail, secondary = true)
    values.forEachIndexed { index, value ->
        LightRow(
            title = entries[index],
            detail = if (value == selected) context.getString(R.string.light_selected) else null,
            onClick = { onSelected(value) },
        )
    }
}

@Composable
private fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    androidx.compose.foundation.layout.Column(modifier = Modifier) {
        LightTopBar(
            leftAction = LightTopBarBackAction(context.getString(R.string.light_action_back), onBack),
            center = LightTopBarCenter.Text(title),
        )
        LightScrollContainer(modifier = Modifier.weight(1f)) { content() }
    }
}

private fun saveUnit(key: String, value: String) {
    GBApplication.getPrefs().preferences.edit().putString(key, value).apply()
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        GBApplication.deviceService().onSendConfiguration(key)
    }
}

private fun saveBoolean(key: String, value: Boolean) {
    GBApplication.getPrefs().preferences.edit().putBoolean(key, value).apply()
}
