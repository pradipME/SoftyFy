package com.softyfy.app.player

import androidx.media3.common.C
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticsPolicyTest {
    @Test
    fun attaches_only_when_supported_available_enabled_and_session_is_valid() {
        assertTrue(HapticsPolicy.shouldAttach(true, true, true, 7))
        assertFalse(HapticsPolicy.shouldAttach(false, true, true, 7))
        assertFalse(HapticsPolicy.shouldAttach(true, false, true, 7))
        assertFalse(HapticsPolicy.shouldAttach(true, true, false, 7))
        assertFalse(HapticsPolicy.shouldAttach(true, true, true, C.AUDIO_SESSION_ID_UNSET))
    }
}
