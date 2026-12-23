package com.softyfy.app.player

/**
 * Decides what playback should do on Android audio focus events.
 *
 * ExoPlayer's built-in focus handling pauses on AUDIOFOCUS_LOSS (permanent)
 * and on AUDIOFOCUS_LOSS_TRANSIENT from keyguard/notification sounds that
 * never send AUDIOFOCUS_GAIN back. On a phone this looks like "the song
 * pauses when I lock the screen or leave the app".
 *
 * Policy:
 * - Phone calls/ringing: pause, then resume when focus returns.
 * - Any other transient steal (lock screen, notification, assistant): duck
 *   volume instead of pausing, and restore on GAIN.
 * - Permanent loss while music is still wanted: re-request focus shortly
 *   after; only pause if another media app actually holds it.
 */
class AudioFocusPolicy(
    private val inCallProvider: () -> Boolean = { false },
) {
    enum class Action { NONE, DUCK, RESTORE, PAUSE, RESUME, REQUEST_FOCUS, ABANDON }

    var wantsPlayback: Boolean = false
        private set

    var focusHeld: Boolean = false
        private set

    var ducked: Boolean = false
        private set

    var pausedByFocus: Boolean = false
        private set

    fun onUserPlay(): Action {
        wantsPlayback = true
        pausedByFocus = false
        ducked = false
        return if (focusHeld) Action.RESUME else Action.REQUEST_FOCUS
    }

    fun onUserPause(): Action {
        wantsPlayback = false
        focusHeld = false
        pausedByFocus = false
        ducked = false
        return Action.ABANDON
    }

    /**
     * Explicit pause by the user. Keep audio focus (and the foreground media
     * notification) so another app's sheet does not take over the lock screen;
     * focus is abandoned as soon as another app takes it or the service ends.
     */
    fun onUserPauseKeepFocus(): Action {
        wantsPlayback = false
        pausedByFocus = false
        ducked = false
        return Action.RESTORE
    }

    fun onFocusGranted(): Action {
        focusHeld = true
        pausedByFocus = false
        ducked = false
        return if (wantsPlayback) Action.RESUME else Action.NONE
    }

    fun onFocusLostTransient(canDuck: Boolean): Action {
        focusHeld = false
        if (inCallProvider()) {
            ducked = false
            pausedByFocus = true
            return Action.PAUSE
        }
        // ducked even for AUDIOFOCUS_LOSS_TRANSIENT: keyguard sounds and
        // notification tones must not interrupt music on lock screen.
        ducked = true
        pausedByFocus = false
        return Action.DUCK
    }

    fun onFocusLost(): Action {
        focusHeld = false
        ducked = false
        if (!wantsPlayback) return Action.ABANDON
        if (inCallProvider()) {
            pausedByFocus = true
            return Action.PAUSE
        }
        return Action.REQUEST_FOCUS
    }

    /** A delayed re-request failed because another app is actively playing. */
    fun onFocusRetryDenied(): Action {
        focusHeld = false
        ducked = false
        pausedByFocus = true
        return Action.PAUSE
    }
}
