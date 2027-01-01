package com.softyfy.app.player

import android.media.audiofx.HapticGenerator
import android.os.Build
import android.util.Log
import androidx.media3.common.C

/** Best-effort audio-coupled haptics. Failures never interrupt audio playback. */
class HapticsController {
    private var generator: HapticGenerator? = null
    private var sessionId = C.AUDIO_SESSION_ID_UNSET
    private var enabled = false

    companion object {
        private const val TAG = "SoftyFyHaptics"

        fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            try {
                HapticGenerator.isAvailable()
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not check haptic support", e)
                false
            }
    }

    @Synchronized
    fun attach(newSessionId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !isSupported() ||
            newSessionId == C.AUDIO_SESSION_ID_UNSET
        ) {
            releaseInternal()
            return
        }
        if (newSessionId == sessionId) {
            applyEnabled()
            return
        }

        releaseInternal()
        sessionId = newSessionId
        applyEnabled()
    }

    @Synchronized
    fun setEnabled(value: Boolean) {
        enabled = value
        applyEnabled()
    }

    @Synchronized
    fun release() = releaseInternal()

    private fun applyEnabled() {
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val available = supported && isSupported()
        if (!HapticsPolicy.shouldAttach(supported, available, enabled, sessionId)) {
            try {
                generator?.setEnabled(false)
            } catch (e: RuntimeException) {
                Log.w(TAG, "Could not disable haptics", e)
            }
            if (!enabled) {
                try {
                    generator?.release()
                } catch (e: RuntimeException) {
                    Log.w(TAG, "Could not release disabled haptics", e)
                }
                generator = null
            }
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

    private fun releaseInternal() {
        try {
            generator?.release()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not release haptic generator", e)
        }
        generator = null
        sessionId = C.AUDIO_SESSION_ID_UNSET
    }
}
