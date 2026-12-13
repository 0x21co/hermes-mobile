package com.m57.hermescontrol.ui.common

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.m57.hermescontrol.data.local.AuthManager

/** One-shot length for devices without predefined effects (API 26–28). */
private const val FALLBACK_CLICK_MS = 12L

/**
 * Returns a function that plays a short, crisp click (the standard click, lighter than heavy).
 *
 * Used on navigation taps (back, the chat menu, the bot pill). It does nothing while
 * the user has turned haptic feedback off in Settings → General.
 */
@Composable
fun rememberHapticClick(): () -> Unit {
    val context = LocalContext.current
    val enabled by AuthManager.hapticFeedbackEnabledFlow.collectAsStateWithLifecycle()
    val vibrator = remember(context) { context.vibrator() }
    return remember(vibrator, enabled) {
        {
            if (enabled && vibrator?.hasVibrator() == true) {
                val effect =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                    } else {
                        VibrationEffect.createOneShot(FALLBACK_CLICK_MS, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                vibrator.vibrate(effect)
            }
        }
    }
}

private fun Context.vibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
    }
