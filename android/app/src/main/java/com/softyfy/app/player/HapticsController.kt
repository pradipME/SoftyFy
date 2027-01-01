package com.softyfy.app.player

import android.content.Context
import android.media.audiofx.HapticGenerator
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import androidx.media3.common.C
import kotlin.math.max
import kotlin.math.min

/**
 * Best-effort music haptics.
 *
 * Preferred path: Android [HapticGenerator] attached to the active ExoPlayer
 * audio session (true audio-coupled haptics, when the device HAL supports it).
 *
 * Fallback path: audio-reactive vibration driven by decoded PCM energy reported
 * by [PlaybackHapticAudioProcessor]. This uses playback audio only (no mic) and
 * is used only when HapticGenerator is unavailable but a vibrator exists.
 * It detects energy onsets (beats/transients) instead of pulsing continuously.
 * Failures never interrupt audio playback.
 */
class HapticsController(context: Context) {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    private var generator: HapticGenerator? = null
    private var sessionId = C.AUDIO_SESSION_ID_UNSET
    private var enabled = false
    private var playing = false

    // Fallback state (playback-thread writes level, vibration throttled by time).
    @Volatile private var lastPulseAtMs = 0L
    @Volatile private var avgLevel = 0f

    companion object {
        private const val TAG = "SoftyFyHaptics"
        private const val MIN_PULSE_INTERVAL_MS = 110L
        private const val MIN_LEVEL = 0.03f
        private const val MIN_ONSET = 0.012f
        private const val PULSE_MS = 24L

        fun isAudioCoupledSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            try {
                HapticGenerator.isAvailable()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not check haptic support", e)
                false
            }

        fun hasVibrator(context: Context): Boolean {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.applicationContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            return vibrator?.hasVibrator() == true
        }

        fun mode(context: Context): HapticsPolicy.Mode =
            HapticsPolicy.mode(isAudioCoupledSupported(), hasVibrator(context))

        /** Row is shown when any real haptics path exists. */
        fun isSupported(context: Context): Boolean = mode(context) != HapticsPolicy.Mode.UNSUPPORTED
    }

    fun mode(): HapticsPolicy.Mode = HapticsPolicy.mode(isAudioCoupledSupported(), vibrator?.hasVibrator() == true)

    @Synchronized
    fun attach(newSessionId: Int) {
        if (newSessionId == sessionId) {
            applyEnabled()
            return
        }
        releaseGenerator()
        sessionId = newSessionId
        applyEnabled()
    }

    @Synchronized
    fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) cancelFallbackPulse()
        applyEnabled()
    }

    @Synchronized
    fun setPlaying(isPlaying: Boolean) {
        playing = isPlaying
        if (!isPlaying) cancelFallbackPulse()
    }

    /**
     * Called from an ExoPlayer audio playback thread. Must stay cheap and never
     * throw. Drives the fallback vibrator only when HapticGenerator is unavailable.
     */
    fun onAudioLevel(rms: Float) {
        if (!enabled || !playing) return
        if (mode() != HapticsPolicy.Mode.AUDIO_REACTIVE_FALLBACK) return
        val level = rms.coerceIn(0f, 1f)
        val prevAvg = avgLevel
        // Slow baseline follows overall loudness; onset is a sudden rise above it.
        avgLevel = (prevAvg * 0.92f) + (level * 0.08f)

        val onset = level - prevAvg
        val dynamicThreshold = max(MIN_LEVEL, prevAvg * 1.30f)
        if (level < dynamicThreshold || onset < MIN_ONSET) return

        val now = SystemClock.uptimeMillis()
        if (now - lastPulseAtMs < MIN_PULSE_INTERVAL_MS) return
        lastPulseAtMs = now

        // Stronger hits => stronger pulse. Keep range safe for common phone motors.
        val strength = ((onset / 0.18f) + ((level - dynamicThreshold) / 0.25f)).coerceIn(0f, 1f)
        val amplitude = min(255, (70 + (strength * 170f).toInt()))
        pulse(amplitude)
    }

    @Synchronized
    fun release() {
        cancelFallbackPulse()
        releaseGenerator()
        sessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun applyEnabled() {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val available = isAudioCoupledSupported()
        if (!HapticsPolicy.shouldAttach(supported, available, enabled, sessionId)) {
            try {
                generator?.setEnabled(false)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not disable haptics", e)
            }
            if (!enabled) releaseGenerator()
            return
        }

        try {
            if (generator == null) generator = HapticGenerator.create(sessionId)
            generator?.setEnabled(true)
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not enable haptics", e)
            generator = null
        }
    }

    private fun pulse(amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(PULSE_MS, amplitude))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(PULSE_MS)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "Fallback vibration failed", e)
        }
    }

    private fun cancelFallbackPulse() {
        try {
            vibrator?.cancel()
        } catch (_: RuntimeException) {
        }
        avgLevel = 0f
    }

    private fun releaseGenerator() {
        try {
            generator?.release()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not release haptic generator", e)
        }
        generator = null
    }
}
