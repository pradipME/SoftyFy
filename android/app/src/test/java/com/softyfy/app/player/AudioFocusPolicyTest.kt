package com.softyfy.app.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFocusPolicyTest {

    @Test
    fun lock_screen_transient_focus_loss_ducks_instead_of_pausing() {
        val policy = AudioFocusPolicy()
        assertEquals(AudioFocusPolicy.Action.REQUEST_FOCUS, policy.onUserPlay())
        assertEquals(AudioFocusPolicy.Action.RESUME, policy.onFocusGranted())

        assertEquals(
            AudioFocusPolicy.Action.DUCK,
            policy.onFocusLostTransient(canDuck = false),
        )
        assertTrue(policy.ducked)
        assertTrue(policy.wantsPlayback)
        assertFalse(policy.pausedByFocus)

        assertEquals(AudioFocusPolicy.Action.RESUME, policy.onFocusGranted())
        assertFalse(policy.ducked)
    }

    @Test
    fun phone_call_pauses_and_resumes_only_after_focus_returns() {
        var inCall = false
        val policy = AudioFocusPolicy(inCallProvider = { inCall })
        policy.onUserPlay()
        policy.onFocusGranted()

        inCall = true
        assertEquals(AudioFocusPolicy.Action.PAUSE, policy.onFocusLostTransient(canDuck = true))
        assertTrue(policy.pausedByFocus)
        assertTrue(policy.wantsPlayback)

        inCall = false
        assertEquals(AudioFocusPolicy.Action.RESUME, policy.onFocusGranted())
        assertFalse(policy.pausedByFocus)
    }

    @Test
    fun permanent_focus_loss_never_pauses_music_outside_calls() {
        val policy = AudioFocusPolicy()
        policy.onUserPlay()
        policy.onFocusGranted()

        assertEquals(AudioFocusPolicy.Action.REQUEST_FOCUS, policy.onFocusLost())
        assertTrue(policy.wantsPlayback)
        assertTrue(policy.ducked)
        assertFalse(policy.pausedByFocus)

        assertEquals(AudioFocusPolicy.Action.NONE, policy.onFocusRetryDenied())
        assertTrue(policy.wantsPlayback)
        assertFalse(policy.pausedByFocus)
    }

    @Test
    fun user_pause_keeps_focus_so_spotify_sheet_does_not_take_over() {
        val policy = AudioFocusPolicy()
        policy.onUserPlay()
        policy.onFocusGranted()

        assertEquals(AudioFocusPolicy.Action.RESTORE, policy.onUserPauseKeepFocus())
        assertFalse(policy.wantsPlayback)
        assertTrue(policy.focusHeld)
        assertEquals(AudioFocusPolicy.Action.NONE, policy.onFocusGranted())

        // When Spotify actually starts, SoftyFy releases focus cleanly.
        assertEquals(AudioFocusPolicy.Action.ABANDON, policy.onFocusLost())
        assertFalse(policy.focusHeld)
    }

    @Test
    fun explicit_user_pause_abandons_focus_and_does_not_auto_resume() {
        val policy = AudioFocusPolicy()
        policy.onUserPlay()
        policy.onFocusGranted()

        assertEquals(AudioFocusPolicy.Action.ABANDON, policy.onUserPause())
        assertFalse(policy.wantsPlayback)
        assertFalse(policy.focusHeld)
        assertEquals(AudioFocusPolicy.Action.ABANDON, policy.onFocusLost())
        assertEquals(AudioFocusPolicy.Action.NONE, policy.onFocusGranted())
        assertEquals(AudioFocusPolicy.Action.RESUME, policy.onUserPlay())
    }
}
