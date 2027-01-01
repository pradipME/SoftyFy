package com.softyfy.app.player

import androidx.media3.common.C

/** Pure policy so support, preference and a valid session are easy to verify. */
object HapticsPolicy {
    enum class Mode {
        AUDIO_COUPLED,
        AUDIO_REACTIVE_FALLBACK,
        UNSUPPORTED,
    }

    fun shouldAttach(isApiSupported: Boolean, isDeviceAvailable: Boolean, enabled: Boolean, sessionId: Int): Boolean =
        isApiSupported && isDeviceAvailable && enabled && sessionId != C.AUDIO_SESSION_ID_UNSET

    fun mode(audioCoupledAvailable: Boolean, hasVibrator: Boolean): Mode = when {
        audioCoupledAvailable -> Mode.AUDIO_COUPLED
        hasVibrator -> Mode.AUDIO_REACTIVE_FALLBACK
        else -> Mode.UNSUPPORTED
    }

    fun shouldRunFallback(mode: Mode, enabled: Boolean, isPlaying: Boolean): Boolean =
        mode == Mode.AUDIO_REACTIVE_FALLBACK && enabled && isPlaying
}
