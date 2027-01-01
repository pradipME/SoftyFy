package com.softyfy.app.player

import androidx.media3.common.C
import org.junit.Assert.assertEquals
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

    @Test
    fun mode_prefers_audio_coupled_then_fallback_then_unsupported() {
        assertEquals(HapticsPolicy.Mode.AUDIO_COUPLED, HapticsPolicy.mode(audioCoupledAvailable = true, hasVibrator = true))
        assertEquals(HapticsPolicy.Mode.AUDIO_COUPLED, HapticsPolicy.mode(audioCoupledAvailable = true, hasVibrator = false))
        assertEquals(HapticsPolicy.Mode.AUDIO_REACTIVE_FALLBACK, HapticsPolicy.mode(audioCoupledAvailable = false, hasVibrator = true))
        assertEquals(HapticsPolicy.Mode.UNSUPPORTED, HapticsPolicy.mode(audioCoupledAvailable = false, hasVibrator = false))
    }

    @Test
    fun fallback_runs_only_for_enabled_playing_fallback_mode() {
        assertTrue(HapticsPolicy.shouldRunFallback(HapticsPolicy.Mode.AUDIO_REACTIVE_FALLBACK, enabled = true, isPlaying = true))
        assertFalse(HapticsPolicy.shouldRunFallback(HapticsPolicy.Mode.AUDIO_REACTIVE_FALLBACK, enabled = false, isPlaying = true))
        assertFalse(HapticsPolicy.shouldRunFallback(HapticsPolicy.Mode.AUDIO_REACTIVE_FALLBACK, enabled = true, isPlaying = false))
        assertFalse(HapticsPolicy.shouldRunFallback(HapticsPolicy.Mode.AUDIO_COUPLED, enabled = true, isPlaying = true))
        assertFalse(HapticsPolicy.shouldRunFallback(HapticsPolicy.Mode.UNSUPPORTED, enabled = true, isPlaying = true))
    }
}
