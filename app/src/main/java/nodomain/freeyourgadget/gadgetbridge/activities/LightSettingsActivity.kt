package nodomain.freeyourgadget.gadgetbridge.activities

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.input.KeyboardType
import nodomain.freeyourgadget.gadgetbridge.BuildConfig
import nodomain.freeyourgadget.gadgetbridge.GBApplication
import nodomain.freeyourgadget.gadgetbridge.R
import nodomain.freeyourgadget.gadgetbridge.activities.beam.BeamBoardActivity
import nodomain.freeyourgadget.gadgetbridge.model.ActivityUser
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamBottomBar
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamCaps
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamHero
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamListItem
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamScreen
import nodomain.freeyourgadget.gadgetbridge.ui.light.BeamSpace
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightText
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextInput
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTextVariant
import nodomain.freeyourgadget.gadgetbridge.ui.light.LightTheme
import nodomain.freeyourgadget.gadgetbridge.ui.light.beamInset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Beam's settings: only what changes what the board shows, plus backup and About. One plain
 * uppercase list, each item a page of its own. Gadgetbridge's notification, interface and
 * integration settings are left out on purpose.
 */
class LightSettingsActivity : AbstractGBActivity(), LightNativeScreen {
    private var destination by mutableStateOf(Destination.Home)
    private var restoreFrom by mutableStateOf<Uri?>(null)

    private val backupTo = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) runBackup(uri, "export")
    }
    private val pickBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            restoreFrom = uri
            destination = Destination.ConfirmRestore
        }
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
                    when (destination) {
                        Destination.Home -> Home()
                        Destination.Profile -> ProfileSettings(::back)
                        Destination.Units -> UnitsSettings(::back)
                        Destination.Backup -> Backup()
                        Destination.ConfirmRestore -> ConfirmRestore()
                        Destination.About -> AboutBeam(::back)
                    }
                }
            }
        })
    }

    private fun back() {
        destination = when (destination) {
            Destination.Home -> return finish()
            Destination.ConfirmRestore -> Destination.Backup
            else -> Destination.Home
        }
    }

    @Composable
    private fun Home() {
        BeamScreen(getString(R.string.action_settings), ::back) {
            BeamListItem(getString(R.string.beam_profile), { destination = Destination.Profile })
            BeamListItem(getString(R.string.pref_title_unit_system), { destination = Destination.Units })
            BeamListItem(getString(R.string.beam_menu_edit_board), {
                startActivity(Intent(this@LightSettingsActivity, BeamBoardActivity::class.java))
            })
            BeamListItem(getString(R.string.beam_backup), { destination = Destination.Backup })
            BeamListItem(getString(R.string.beam_about), { destination = Destination.About })
        }
    }

    @Composable
    private fun Backup() {
        BeamScreen(getString(R.string.beam_backup), ::back) {
            BeamListItem(getString(R.string.beam_backup_save), {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
                backupTo.launch("beam-$stamp.zip")
            })
            BeamListItem(getString(R.string.beam_backup_restore), { pickBackup.launch(arrayOf("application/zip")) })
            Spacer(Modifier.weight(1f))
            Note(getString(R.string.beam_backup_note))
        }
    }

    /** Restoring overwrites everything, so it gets its own page and its own word in the bottom bar. */
    @Composable
    private fun ConfirmRestore() {
        BeamScreen(
            getString(R.string.beam_backup_restore),
            ::back,
            bottom = {
                BeamBottomBar(getString(R.string.beam_backup_restore_confirm), onLabel = {
                    restoreFrom?.let {
                        GBApplication.deviceService().disconnect()
                        runBackup(it, "import")
                    }
                    destination = Destination.Home
                })
            },
        ) {
            Spacer(Modifier.weight(1f))
            Note(getString(R.string.beam_backup_restore_warning), secondary = false)
            Spacer(Modifier.weight(1f))
        }
    }

    private fun runBackup(uri: Uri, action: String) {
        startActivity(
            Intent(this, BackupRestoreProgressActivity::class.java)
                .putExtra(BackupRestoreProgressActivity.EXTRA_URI, uri)
                .putExtra(BackupRestoreProgressActivity.EXTRA_ACTION, action),
        )
    }

    private enum class Destination { Home, Profile, Units, Backup, ConfirmRestore, About }
}

@Composable
private fun ColumnScope.Note(text: String, secondary: Boolean = true) {
    LightText(
        text,
        LightTextVariant.Copy,
        Modifier.fillMaxWidth().padding(horizontal = beamInset()),
        secondary = secondary,
    )
}

/** Birth date, height, weight and sleep goal: what heart-rate zones, calories and goals are based on. */
@Composable
private fun ProfileSettings(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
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
    @Composable
    fun Field(label: String, value: String, hint: String, number: Boolean, onChange: (String) -> Unit) {
        Spacer(Modifier.height(BeamSpace.group()))
        BeamCaps(label)
        LightTextInput(
            value, onChange, hint,
            Modifier.padding(horizontal = beamInset()),
            keyboardType = if (number) KeyboardType.Number else KeyboardType.Text,
        )
    }
    BeamScreen(context.getString(R.string.beam_profile), onBack, scroll = true) {
        Field(context.getString(R.string.beam_birth_date), birth, "YYYY-MM-DD", false) {
            birth = it
            save(ActivityUser.PREF_USER_DATE_OF_BIRTH, it, runCatching { java.time.LocalDate.parse(it) }.isSuccess)
        }
        Field(context.getString(R.string.beam_height_cm), height, "175", true) {
            height = it
            save(ActivityUser.PREF_USER_HEIGHT_CM, it, it.toIntOrNull()?.let { v -> v in 50..250 } == true)
        }
        Field(context.getString(R.string.beam_weight_kg), weight, "70", true) {
            weight = it
            save(ActivityUser.PREF_USER_WEIGHT_KG, it, it.toIntOrNull()?.let { v -> v in 20..300 } == true)
        }
        Field(context.getString(R.string.beam_sleep_goal_min), sleep, "480", true) {
            sleep = it
            save(ActivityUser.PREF_USER_SLEEP_DURATION_MINUTES, it, it.toIntOrNull()?.let { v -> v in 60..900 } == true)
        }
        Spacer(Modifier.height(BeamSpace.group()))
        Note(context.getString(R.string.beam_profile_why))
    }
}

@Composable
private fun AboutBeam(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    BeamScreen(context.getString(R.string.beam_about), onBack) {
        BeamHero(BuildConfig.VERSION_NAME, context.getString(R.string.beam_version), null)
        Spacer(Modifier.height(BeamSpace.group()))
        Note(context.getString(R.string.beam_about_text), secondary = false)
        Spacer(Modifier.weight(1f))
        Note(context.getString(R.string.beam_about_built_on))
        Spacer(Modifier.height(BeamSpace.line()))
        BeamListItem(context.getString(R.string.beam_source), {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/keegantaylor518/beamforked")))
        })
    }
}

@Composable
private fun UnitsSettings(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = GBApplication.getPrefs().preferences
    var distance by remember { mutableStateOf(preferences.getString("unit_distance", "metric") ?: "metric") }
    var temperature by remember { mutableStateOf(preferences.getString("unit_temperature", "celsius") ?: "celsius") }
    var weight by remember { mutableStateOf(preferences.getString("unit_weight", "kilogram") ?: "kilogram") }

    BeamScreen(context.getString(R.string.pref_title_unit_system), onBack, scroll = true) {
        UnitChoice(
            context.getString(R.string.pref_title_unit_distance), distance,
            context.resources.getStringArray(R.array.pref_entries_unit_system),
            context.resources.getStringArray(R.array.pref_values_unit_system),
        ) { distance = it; saveUnit("unit_distance", it) }
        UnitChoice(
            context.getString(R.string.pref_title_unit_temperature), temperature,
            context.resources.getStringArray(R.array.temperature_scales),
            context.resources.getStringArray(R.array.temperature_scales_values),
        ) { temperature = it; saveUnit("unit_temperature", it) }
        UnitChoice(
            context.getString(R.string.pref_title_unit_weight), weight,
            context.resources.getStringArray(R.array.weight_scale_units),
            context.resources.getStringArray(R.array.weight_scale_values),
        ) { weight = it; saveUnit("unit_weight", it) }
    }
}

/** A group name in capitals, then its options: the chosen one white with a dot, the rest gray. */
@Composable
private fun UnitChoice(
    title: String,
    selected: String,
    entries: Array<String>,
    values: Array<String>,
    onSelected: (String) -> Unit,
) {
    Spacer(Modifier.height(BeamSpace.group()))
    BeamCaps(title)
    values.forEachIndexed { index, value ->
        // Gadgetbridge also offers jin and other regional weights; Beam keeps kg and lb.
        if (value !in setOf("kilogram", "pound", "metric", "imperial", "celsius", "fahrenheit") && value != selected) return@forEachIndexed
        val chosen = value == selected
        BeamListItem(
            (if (chosen) "• " else "") + entries[index],
            { onSelected(value) },
            enabled = true,
            dimmed = !chosen,
        )
    }
}

private fun saveUnit(key: String, value: String) {
    GBApplication.getPrefs().preferences.edit().putString(key, value).apply()
    android.os.Handler(android.os.Looper.getMainLooper()).post {
        GBApplication.deviceService().onSendConfiguration(key)
    }
}
