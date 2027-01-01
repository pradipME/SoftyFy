package com.softyfy.app.player

import androidx.media3.common.C

/** Pure policy so support, preference and a valid session are easy to verify. */
object HapticsPolicy {
    fun shouldAttach(isApiSupported: Boolean, isDeviceAvailable: Boolean, enabled: Boolean, sessionId: Int): Boolean =
        isApiSupported && isDeviceAvailable && enabled && sessionId != C.AUDIO_SESSION_ID_UNSET
}
