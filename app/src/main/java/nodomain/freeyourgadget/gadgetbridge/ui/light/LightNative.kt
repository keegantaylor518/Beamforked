package nodomain.freeyourgadget.gadgetbridge.ui.light

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role

/**
 * LightOS interaction behavior, following the Light SDK (sdk/ui LightClickable.kt, LightVibrator.kt;
 * MIT, The Light Phone): taps show no ripple or highlight, and give a short haptic tick on
 * finger-down when the user has touch feedback on.
 *
 * Inside LightOS tools the haptics switch comes from LightOS itself; Beam runs as a sideloaded app
 * without the SDK service, so it reads Android's own touch-feedback setting instead.
 */
fun Modifier.lightClickable(
    enabled: Boolean = true,
    onClickLabel: String? = null,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val context = LocalContext.current
    val haptics = enabled && touchFeedbackOn(context)
    pointerInput(haptics) {
        if (!haptics) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            lightTick(context)
        }
    }.clickable(
        interactionSource = null,
        indication = null,
        enabled = enabled,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
}

private fun touchFeedbackOn(context: Context): Boolean = runCatching {
    Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 1
}.getOrDefault(false)

/** The LightOS click: a 45 ms touch vibration. */
fun lightTick(context: Context) {
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val vibrator = context.applicationContext.getSystemService(VibratorManager::class.java)
                ?.defaultVibrator?.takeIf { it.hasVibrator() } ?: return
            vibrator.vibrate(
                VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE),
                VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH),
            )
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(45, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }
}
