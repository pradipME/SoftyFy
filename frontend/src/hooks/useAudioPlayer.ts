import { useCallback, useEffect, useRef } from 'react'
import type { PlaybackStatus, QualityTier } from '../context/playerReducer'
import {
  bufferedAheadOf,
  bufferedMeasurableAhead,
  bufferedRangesText,
  connectionSummary,
  logApp,
  round,
} from '../lib/mediaDebug'
import { recordLoadSample } from '../lib/networkMemory'

export interface AudioPlayerHandlers {
  onTimeUpdate: (time: number) => void
  onDurationChange: (duration: number) => void
  onStatusChange: (status: PlaybackStatus) => void
  onError: () => void
  onEnded: () => void
  onRecoveryStart: () => void
  /** Called once a source becomes playable so callers remember the working URL. */
  onSourceReady: (songId: string, src: string) => void
}

const STALL_TIMEOUT_MS = 10_000
/**
 * HARD ceiling on recovery reloads for a SINGLE song load.
 *
 * The initial load + this many retries are all the media loads a song gets
 * before a visible error replaces silent buffering. Each reload of a failing
 * Drive URL is ONE real Google request (a single key is baked into the URL),
 * so with 1 retry a dead song peaks around 2 network requests per load
 * attempt — far below the 8× same-URL hammering observed. Recovery never
 * resets this counter mid-loop (a bug fixed in onError), so the budget cannot
 * spin back to zero.
 */
const MAX_RECOVERY_ATTEMPTS = 1
const NEAR_END_THRESHOLD_S = 2
/** Base delay for retrying a single (the only) candidate URL. Doubles per
 *  attempt, capped at 4 s, so a dead stream is not hammered into an instant
 *  reload loop. */
const RECOVERY_BACKOFF_MS = 1000
const RECOVERY_BACKOFF_MAX_MS = 4000

/** How recently a `timeupdate` must have advanced currentTime to count as real
 *  playback progress. onPlaying/onCanPlay only disarm the stall watchdog when
 *  there is such evidence, so a thin-buffer "flutter" that never makes progress
 *  cannot keep resetting the 10 s escalation clock forever. */
const PROGRESS_EVIDENCE_MS = 1500

/** Minimum buffer (seconds) required before a fresh song is reported "playing". */
const MIN_START_BUFFER_S = 5
const BUFFER_GUARD_POLL_MS = 300
const BUFFER_GUARD_MAX_MS = 12_000

/**
 * Per-song measurement of what the network actually delivered, gathered for
 * free from the load that is already happening (see `lib/networkMemory`):
 * how long until {@link MIN_START_BUFFER_S} of runway was buffered, plus how
 * many times playback stalled. Folded into the session memory when the song is
 * over so the NEXT song's tier can be chosen from evidence instead of a guess.
 */
interface LoadMeasurement {
  songId: string
  quality: QualityTier
  /** Epoch ms the media load started. */
  startedAt: number
  /** ms until the runway was filled; null until measured, and after a give-up. */
  timeToBufferMs: number | null
  stalls: number
}

/**
 * Wraps a single shared HTMLAudioElement. The PlayerProvider owns the result,
 * so exactly one audio element lives for the whole app and playback survives
 * page navigation.
 *
 * `loadAndPlay(songId, srcs, startAt, shouldPlay, quality)` is the only playback
 * entry point. `srcs` is an ordered list of URLs for one song (see
 * `buildAudioCandidates`). Songs have exactly ONE candidate — a GitHub Release
 * asset URL (softyfy-audio-v1) — replacing Drive streaming after Google's
 * anti-abuse flagging 403'd every API key AND the keyless download endpoints
 * reject browser cross-site media requests. GitHub serves the asset with byte
 * ranges (206), no key, nothing to flag. `quality` is the tier the caller
 * already decided for this song; it is only recorded so the load can be
 * measured and compared against later ones.
 *
 * ## Stall / error recovery
 * When the network stalls mid-playback (`waiting` / `stalled`) a watchdog
 * timer starts; if no progress happens within {@link STALL_TIMEOUT_MS} we
 * force-recover by re-loading the current URL, preserving the playback
 * position. Drive throttles some connections so slowly that only `waiting`
 * fires (never `stalled`), so both events arm the watchdog. Transient media
 * errors do the same. Because every source list is a single entry, recovery
 * retries that one URL with escalating backoff up to
 * {@link MAX_RECOVERY_ATTEMPTS} times before `onError` fires so the UI can
 * give up.
 */
export function useAudioPlayer(handlers: AudioPlayerHandlers) {
  const handlersRef = useRef(handlers)
  handlersRef.current = handlers

  const audioRef = useRef<HTMLAudioElement | null>(null)
  if (audioRef.current === null) {
    audioRef.current = new Audio()
  }

  const lastSrcRef = useRef<string | null>(null)
  const candidatesRef = useRef<string[]>([])
  const candidateIndexRef = useRef(0)
  const songIdRef = useRef<string | null>(null)
  const suppressLoadingRef = useRef(false)
  const stallTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const recoveryTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const retryCountRef = useRef(0)
  const recoveringRef = useRef(false)
  const stallFlagRef = useRef(false)
  const pendingStartBufferRef = useRef(false)
  const bufferGuardTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const bufferGuardDeadlineRef = useRef(0)
  const lastEventLogAtRef = useRef<Record<string, number>>({})
  /** Wall-clock time / currentTime of the last `timeupdate` that advanced
   *  currentTime. Used to prove real playback progress before the stall
   *  watchdog is disarmed. */
  const lastProgressAtRef = useRef(0)
  const lastProgressValueRef = useRef(0)
  /** True while the most recent pause was the USER's explicit action (pauseAudio).
   *  Lets the end-of-song detection distinguish "I stopped on purpose" from
   *  "the element ran out of data at the end without firing `ended`". */
  const userPausedRef = useRef(false)
  /** Guards the end-of-song handlers (ended event, pause/tail fallbacks) against
   *  firing auto-advance twice in a row for the same song end. */
  const endHandledRef = useRef(false)
  /** True while a NEW source is being loaded for playback. The element fires a
   *  `pause` event during `load()` while its old duration/currentTime are still
   *  visible. In the background (slow metadata) that pause looks like "at the
   *  end of the song" and used to trigger another AUTO_NEXT, which left the
   *  freshly started track paused. */
  const loadingNewSourceRef = useRef(false)
  /** Playback intent independent of React state. Used to resume after browser
   *  background/lock-screen interruptions that reject play() while hidden. */
  const shouldResumeRef = useRef(false)
  const hiddenResumeTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const hiddenResumeAttemptsRef = useRef(0)
  /** The load being measured right now, if any. Flushed into the session
   *  network memory when the song ends or the next one starts. */
  const loadMeasureRef = useRef<LoadMeasurement | null>(null)

  /** Hands the finished song's measurement to the network memory, once. */
  const flushLoadSample = useCallback(() => {
    const measurement = loadMeasureRef.current
    loadMeasureRef.current = null
    if (measurement === null) return
    recordLoadSample({
      songId: measurement.songId,
      quality: measurement.quality,
      timeToBufferMs: measurement.timeToBufferMs,
      stalls: measurement.stalls,
    })
  }, [])

  /** One `waiting`/`stalled` transition, not one event: a single stall fires
   *  `waiting` and then `stalled` for the same gap in the data. */
  const countStall = useCallback(() => {
    const measurement = loadMeasureRef.current
    if (measurement === null) return
    measurement.stalls += 1
  }, [])

  const clearStallTimer = useCallback(() => {
    if (stallTimerRef.current !== null) {
      clearTimeout(stallTimerRef.current)
      stallTimerRef.current = null
    }
  }, [])

  const clearRecoveryTimer = useCallback(() => {
    if (recoveryTimerRef.current !== null) {
      clearTimeout(recoveryTimerRef.current)
      recoveryTimerRef.current = null
    }
  }, [])

  const clearHiddenResume = useCallback(() => {
    hiddenResumeAttemptsRef.current = 0
    if (hiddenResumeTimerRef.current !== null) {
      clearTimeout(hiddenResumeTimerRef.current)
      hiddenResumeTimerRef.current = null
    }
  }, [])

  /** Buffer is healthy - transition to 'playing' and remember the working URL.
   *  `buffered` is false when the guard gave up at its deadline, in which case
   *  there is no honest time-to-buffer to report. */
  const completeBufferedStart = useCallback((buffered: boolean) => {
    loadingNewSourceRef.current = false
    pendingStartBufferRef.current = false
    if (bufferGuardTimerRef.current !== null) {
      clearTimeout(bufferGuardTimerRef.current)
      bufferGuardTimerRef.current = null
    }
    const audio = audioRef.current
    const songId = songIdRef.current
    const src = lastSrcRef.current
    if (audio === null) return
    // First time the runway is filled is the throughput measurement — the
    // download was already in flight for playback, so this costs nothing.
    const measurement = loadMeasureRef.current
    if (buffered && measurement !== null && measurement.timeToBufferMs === null) {
      measurement.timeToBufferMs = Date.now() - measurement.startedAt
    }
    handlersRef.current.onStatusChange('playing')
    if (songId !== null && src !== null) {
      handlersRef.current.onSourceReady(songId, src)
    }
  }, [])

  /**
   * Reports a finished song exactly ONCE per media load. Every end-of-song
   * signal (the native `ended` event, the pause-at-the-tail fallback, the
   * near-end stall watchdog, and background recovery) funnels through this, so
   * a browser that fires `pause` with `ended` still false and then `ended` a
   * moment later can never advance two songs.
   */
  const handleEnded = useCallback(() => {
    if (endHandledRef.current) return
    endHandledRef.current = true
    // The song is over, so its stalls and time-to-buffer are final. Recording
    // them now means the next song can pick its tier from what really happened.
    flushLoadSample()
    handlersRef.current.onEnded()
  }, [flushLoadSample])

  const scheduleHiddenResumeRef = useRef<() => void>(() => {})
  const scheduleHiddenResume = useCallback(() => {
    if (!shouldResumeRef.current || userPausedRef.current) return
    if (!document.hidden) return
    if (hiddenResumeTimerRef.current !== null) return
    // Keep retrying while screen is locked; mobile browsers may reject play()
    // until a later background/audio state change.
    if (hiddenResumeAttemptsRef.current >= 240) return
    hiddenResumeTimerRef.current = setTimeout(() => {
      hiddenResumeTimerRef.current = null
      const current = audioRef.current
      if (current === null) return
      if (!shouldResumeRef.current || userPausedRef.current) return
      if (!document.hidden) return
      const d = current.duration
      const atEnd = Number.isFinite(d) && d > 0 && current.currentTime >= d - NEAR_END_THRESHOLD_S
      if (current.ended || atEnd) {
        handleEnded()
        return
      }
      if (!current.paused) {
        hiddenResumeAttemptsRef.current = 0
        return
      }
      hiddenResumeAttemptsRef.current += 1
      try {
        const p = current.play()
        if (p !== undefined && typeof (p as Promise<void>).catch === 'function') {
          void (p as Promise<void>).catch(() => {
            if (shouldResumeRef.current && !userPausedRef.current && document.hidden) {
              scheduleHiddenResumeRef.current()
            }
          })
        }
      } catch {
        scheduleHiddenResumeRef.current()
      }
    }, 2000)
  }, [handleEnded])
  scheduleHiddenResumeRef.current = scheduleHiddenResume


  const clearBufferGuard = useCallback(() => {
    pendingStartBufferRef.current = false
    if (bufferGuardTimerRef.current !== null) {
      clearTimeout(bufferGuardTimerRef.current)
      bufferGuardTimerRef.current = null
    }
  }, [])



  /**
   * Initial-startup buffer guard: when a song starts with less than
   * {@link MIN_START_BUFFER_S} of media buffered ahead (cellular, large file,
   * first play), keep the loading state up until there is real runway instead
   * of flagging "playing" exactly at the buffering edge and stalling a moment
   * later. Never blocks forever - past {@link BUFFER_GUARD_MAX_MS} it plays
   * regardless.
   *
   * Critically, the guard chain is armed from `loadAndPlay`/`recoverToCandidate`
   * (not only from the element's `playing` event), so a stall that never
   * reaches `playing` still hits the {@link BUFFER_GUARD_MAX_MS} give-up
   * instead of holding "loading" forever.
   */
  const startBufferedStart = useCallback(() => {
    const audio = audioRef.current
    if (audio === null) return
    const healthy = () => {
      const current = audioRef.current
      if (current === null) return false
      const ahead = bufferedMeasurableAhead(current, current.currentTime)
      return ahead === null || ahead >= MIN_START_BUFFER_S
    }
    const poll = () => {
      bufferGuardTimerRef.current = null
      if (!pendingStartBufferRef.current) return
      const current = audioRef.current
      if (current === null) return
      // A real media error is handled by the onError → recovery path; stop
      // steering status once it has handed over.
      if (current.error !== null) return
      if (current.paused) {
        // Paused while guarding (user or browser) - the pause event already
        // reported 'paused'; stop steering status.
        clearBufferGuard()
        return
      }
      if (healthy() || Date.now() >= bufferGuardDeadlineRef.current) {
        completeBufferedStart(healthy())
        return
      }
      bufferGuardTimerRef.current = setTimeout(poll, BUFFER_GUARD_POLL_MS)
    }
    // One self-sustaining poll chain per load (re-entrant calls during a
    // waiting/playing flutter just no-op instead of stacking timers).
    if (bufferGuardTimerRef.current !== null) return
    if (bufferGuardDeadlineRef.current === 0) {
      bufferGuardDeadlineRef.current = Date.now() + BUFFER_GUARD_MAX_MS
    }
    if (healthy()) {
      completeBufferedStart(true)
      return
    }
    handlersRef.current.onStatusChange('loading')
    bufferGuardTimerRef.current = setTimeout(poll, BUFFER_GUARD_POLL_MS)
  }, [clearBufferGuard, completeBufferedStart])

  /** Debug logging with per-tag throttling (media events can fire in bursts). */
  const logEvent = useCallback((tag: string, data: () => Record<string, unknown>): void => {
    const now = Date.now()
    const last = lastEventLogAtRef.current[tag] ?? 0
    if (now - last < 2000) return
    lastEventLogAtRef.current[tag] = now
    logApp(tag, data())
  }, [])

  /**
   * Loads the candidates list at the given index, seeking back to `savedTime`
   * once playable, then starts playback. Shared by stall recovery, error
   * recovery, and the initial load-with-resume path.
   */
  const recoverToCandidate = useCallback(
    (index: number, savedTime: number) => {
      const audio = audioRef.current
      const src = candidatesRef.current[index]
      if (audio === null || src === undefined) return

      clearStallTimer()
      clearBufferGuard()
      stallFlagRef.current = false
      endHandledRef.current = false
      userPausedRef.current = false
      candidateIndexRef.current = index
      lastSrcRef.current = src
      loadingNewSourceRef.current = true
      audio.src = src
      audio.load()

      // The recovered host gets the same startup runway guard + give-up
      // deadline as an initial load, so a flutter on a fallback host can never
      // hold the spinner up forever either.
      pendingStartBufferRef.current = true
      bufferGuardDeadlineRef.current = Date.now() + BUFFER_GUARD_MAX_MS
      startBufferedStart()

      const onCanPlay = () => {
        audio.removeEventListener('canplay', onCanPlay)
        try {
          audio.currentTime = savedTime
        } catch {
          // Not seekable yet.
        }
        recoveringRef.current = false
        audio.play().catch((err: unknown) => {
          const isAbort =
            typeof DOMException !== 'undefined' &&
            err instanceof DOMException &&
            err.name === 'AbortError'
          if (isAbort && audio.paused && audio.error === null) {
            loadingNewSourceRef.current = false
            if (shouldResumeRef.current && !userPausedRef.current && document.hidden) {
              scheduleHiddenResume()
              return
            }
            handlersRef.current.onStatusChange('paused')
            return
          }
          if (shouldResumeRef.current && !userPausedRef.current && document.hidden) {
            loadingNewSourceRef.current = false
            scheduleHiddenResume()
            return
          }
          handlersRef.current.onError()
        })
      }
      audio.addEventListener('canplay', onCanPlay)
    },
    [clearStallTimer, clearBufferGuard, startBufferedStart],
  )

  /** Advances to the next URL for the current song, or reports failure. */
  const attemptRecovery = useCallback(() => {
    const audio = audioRef.current
    if (audio === null) return

    handlersRef.current.onRecoveryStart()
    clearRecoveryTimer()
    clearBufferGuard()
    clearStallTimer()
    recoveringRef.current = true

    const list = candidatesRef.current
    const currentIndex = candidateIndexRef.current
    const nextIndex = Math.min(currentIndex + 1, list.length - 1)
    const sameHost = nextIndex === currentIndex

    if (sameHost) {
      // Every source list is a single entry now (Drive songs and local files
      // alike). Recovery retries the SAME URL a HARD-BOUNDED number of times
      // (MAX_RECOVERY_ATTEMPTS) with escalating backoff, then fails fast with
      // a visible error. Each reload is one real Google request (single key
      // in the URL), so the ceiling also caps how many times a dead keyed URL
      // can be hammered per song load.
      retryCountRef.current += 1
      logEvent('player.recovery', () => ({
        songId: songIdRef.current,
        attempt: retryCountRef.current,
        url: lastSrcRef.current,
        backoffMs: Math.min(
          RECOVERY_BACKOFF_MS * 2 ** (retryCountRef.current - 1),
          RECOVERY_BACKOFF_MAX_MS,
        ),
        ...connectionSummary(),
      }))
      if (retryCountRef.current > MAX_RECOVERY_ATTEMPTS) {
        retryCountRef.current = 0
        recoveringRef.current = false
        loadingNewSourceRef.current = false
        handlersRef.current.onError()
        return
      }
      const savedTime = audio.currentTime
      const delay = Math.min(
        RECOVERY_BACKOFF_MS * 2 ** (retryCountRef.current - 1),
        RECOVERY_BACKOFF_MAX_MS,
      )
      recoveryTimerRef.current = setTimeout(() => {
        recoveryTimerRef.current = null
        recoverToCandidate(nextIndex, savedTime)
      }, delay)
      return
    }

    // Multi-entry lists (only reachable for non-Drive sources that opt in)
    // still skip to the next URL per failure; the list bounds total attempts.
    retryCountRef.current = 0
    recoverToCandidate(nextIndex, audio.currentTime)
  }, [clearRecoveryTimer, clearStallTimer, recoverToCandidate, clearBufferGuard, logEvent])

  useEffect(() => {
    const audio = audioRef.current
    if (audio === null) return
    audio.preload = 'auto'

    // Watchdog for "buffering that never resolves". Drive throttles some
    // connections so slowly that the element sits in `waiting` and never fires
    // `stalled`; without this nothing ever advances. Armed by both events,
    // disarmed by `playing`/`canplay`/`pause` or when the user pauses.
    const armBufferTimer = () => {
      if (stallTimerRef.current !== null) return
      if (suppressLoadingRef.current) return
      stallTimerRef.current = setTimeout(() => {
        stallTimerRef.current = null
        const current = audioRef.current
        const parkedAtEnd =
          current !== null &&
          !current.ended &&
          Number.isFinite(current.duration) &&
          current.duration > 0 &&
          current.currentTime >= current.duration - NEAR_END_THRESHOLD_S
        if (parkedAtEnd) {
          // The song ran out of data in its final seconds without firing
          // `ended` (last chunk never flagged as end-of-file). This is NOT a
          // recoverable stall - auto-advance instead of reloading a URL that
          // has nothing left to give.
          handleEnded()
          return
        }
        attemptRecovery()
      }, STALL_TIMEOUT_MS)
    }

    const onTimeUpdate = () => {
      handlersRef.current.onTimeUpdate(audio.currentTime)
      // Advancing currentTime is the only hard evidence of real playback — use
      // it to record progress and disarm the stall watchdog.
      if (audio.currentTime !== lastProgressValueRef.current) {
        lastProgressValueRef.current = audio.currentTime
        lastProgressAtRef.current = Date.now()
        clearStallTimer()
      }
    }
    const onSeeked = () => handlersRef.current.onTimeUpdate(audio.currentTime)
    const onLoadedMetadata = () => handlersRef.current.onDurationChange(audio.duration)
    const onDurationChange = () => handlersRef.current.onDurationChange(audio.duration)
    const onPlay = () => {
      loadingNewSourceRef.current = false
      clearHiddenResume()
      handlersRef.current.onStatusChange('playing')
    }
    const onPlaying = () => {
      stallFlagRef.current = false
      clearHiddenResume()
      // Reset the recovery budget ONLY on evidence of real playback progress.
      // A "playing" pulse from a server that is actually still blocked must
      // not restore a fresh retry budget — that would undercut the hard ceiling
      // and let a dead URL keep hammering.
      if (Date.now() - lastProgressAtRef.current < PROGRESS_EVIDENCE_MS) {
        clearStallTimer()
        retryCountRef.current = 0
      }
      if (
        pendingStartBufferRef.current &&
        (() => {
          const ahead = bufferedMeasurableAhead(audio, audio.currentTime)
          return ahead !== null && ahead < MIN_START_BUFFER_S
        })()
      ) {
        startBufferedStart()
        return
      }
      pendingStartBufferRef.current = false
      handlersRef.current.onStatusChange('playing')
      if (songIdRef.current !== null && lastSrcRef.current !== null) {
        handlersRef.current.onSourceReady(songIdRef.current, lastSrcRef.current)
      }
    }
    const onPause = () => {
      clearStallTimer()
      // `load()` on the next track fires `pause` before its metadata arrives.
      // With the old duration/currentTime still visible this looks like a song
      // end and used to auto-advance twice, leaving the new song paused.
      if (loadingNewSourceRef.current && !userPausedRef.current) {
        if (shouldResumeRef.current && document.hidden) scheduleHiddenResume()
        return
      }
      // Playback stopped at the very end of the file, whether or not the
      // native `ended` event has fired yet (some streams drain the last buffer
      // and pause instead of completing; others flip `ended` too early and then
      // drop the event entirely). Treat it as a finished song and auto-advance —
      // unless the pause was the USER explicitly stopping in the final seconds,
      // which must stay paused. handleEnded's dedup makes the follow-up `ended`
      // event a no-op, so this never advances two songs.
      const duration = audio.duration
      const atEnd =
        Number.isFinite(duration) && duration > 0 && audio.currentTime >= duration - NEAR_END_THRESHOLD_S
      if (atEnd && !userPausedRef.current) {
        handleEnded()
        return
      }
      // Mobile browsers can pause media while hidden/locked. If playback is
      // still intended, keep intent and retry resume while hidden.
      if (!userPausedRef.current && shouldResumeRef.current && !atEnd) {
        if (document.hidden) {
          scheduleHiddenResume()
          return
        }
        void audio.play().catch(() => {})
        return
      }
      handlersRef.current.onStatusChange('paused')
    }
    const onWaiting = () => {
      if (suppressLoadingRef.current) return
      if (!stallFlagRef.current) countStall()
      stallFlagRef.current = true
      logEvent('media.waiting', () => ({
        currentTime: round(audio.currentTime),
        buffered: bufferedRangesText(audio),
        bufferedAhead: round(bufferedAheadOf(audio, audio.currentTime)),
        readyState: audio.readyState,
        ...connectionSummary(),
      }))
      handlersRef.current.onStatusChange('loading')
      armBufferTimer()
    }
    const onStalled = () => {
      if (suppressLoadingRef.current) return
      if (!stallFlagRef.current) countStall()
      stallFlagRef.current = true
      logEvent('media.stalled', () => ({
        currentTime: round(audio.currentTime),
        buffered: bufferedRangesText(audio),
        bufferedAhead: round(bufferedAheadOf(audio, audio.currentTime)),
        readyState: audio.readyState,
        ...connectionSummary(),
      }))
      handlersRef.current.onStatusChange('loading')
      armBufferTimer()
    }
    const onLoadStart = () => {
      if (suppressLoadingRef.current) return
      handlersRef.current.onStatusChange('loading')
      // Some hosts answer with an error body (e.g. a throttled Drive API URL
      // returning 403 HTML) that the media element never turns into an `error`
      // event — it just sits loading. Arming the watchdog on `loadstart` too
      // guarantees we switch hosts even when no event ever fires.
      armBufferTimer()
    }
    const onCanPlay = () => {
      // Like onPlaying: only disarm the watchdog when currentTime has really
      // advanced, so a stall that reaches canplay without actually playing
      // still lets the 10 s watchdog escalate.
      if (Date.now() - lastProgressAtRef.current < PROGRESS_EVIDENCE_MS) clearStallTimer()
      if (stallFlagRef.current) {
        stallFlagRef.current = false
        // A stall resolved into playable data. Report the element's REAL state:
        // reporting 'paused' here while the element is actually playing makes
        // PlayerContext's pause-sync effect call audio.pause() mid-song — a
        // silent freeze after any transient buffer blip.
        handlersRef.current.onStatusChange(audio.paused ? 'paused' : 'playing')
      }
    }
    const onError = () => {
      clearStallTimer()
      stallFlagRef.current = false
      loadingNewSourceRef.current = false
      const mediaError = audio.error
      // MEDIA_ERR_ABORTED fires when *we* reload mid-request — that is not a
      // real failure. Anything else is worth trying on the next URL.
      if (mediaError !== null && mediaError.code === MediaError.MEDIA_ERR_ABORTED) return
      // CRITICAL: do NOT reset retryCountRef here. Resetting before every
      // attemptRecovery made a URL that fails with a hard media `error` retry
      // forever (observed: 8+ identical same-key requests), because the count
      // never reached the MAX_RECOVERY_ATTEMPTS ceiling. The counter only
      // resets on real playback progress or an explicit new play intent.
      attemptRecovery()
    }
    const onEnded = () => handleEnded()

    audio.addEventListener('timeupdate', onTimeUpdate)
    audio.addEventListener('seeked', onSeeked)
    audio.addEventListener('loadedmetadata', onLoadedMetadata)
    audio.addEventListener('durationchange', onDurationChange)
    audio.addEventListener('play', onPlay)
    audio.addEventListener('playing', onPlaying)
    audio.addEventListener('pause', onPause)
    audio.addEventListener('waiting', onWaiting)
    audio.addEventListener('stalled', onStalled)
    audio.addEventListener('loadstart', onLoadStart)
    audio.addEventListener('canplay', onCanPlay)
    audio.addEventListener('error', onError)
    audio.addEventListener('ended', onEnded)

    return () => {
      audio.removeEventListener('timeupdate', onTimeUpdate)
      audio.removeEventListener('seeked', onSeeked)
      audio.removeEventListener('loadedmetadata', onLoadedMetadata)
      audio.removeEventListener('durationchange', onDurationChange)
      audio.removeEventListener('play', onPlay)
      audio.removeEventListener('playing', onPlaying)
      audio.removeEventListener('pause', onPause)
      audio.removeEventListener('waiting', onWaiting)
      audio.removeEventListener('stalled', onStalled)
      audio.removeEventListener('loadstart', onLoadStart)
      audio.removeEventListener('canplay', onCanPlay)
      audio.removeEventListener('error', onError)
      audio.removeEventListener('ended', onEnded)
    }
  }, [attemptRecovery, clearStallTimer, startBufferedStart, handleEnded, logEvent, countStall])

  useEffect(() => {
    return () => {
      clearStallTimer()
      clearBufferGuard()
      clearRecoveryTimer()
      clearHiddenResume()
    }
  }, [clearStallTimer, clearBufferGuard, clearRecoveryTimer, clearHiddenResume])

  const loadAndPlay = useCallback(
    (
      songId: string,
      srcs: string[],
      startAt: number | null,
      shouldPlay: boolean,
      quality: QualityTier = 'hq',
    ) => {
      const audio = audioRef.current
      if (audio === null) return
      if (srcs.length === 0) return
      const preferred = srcs[0]
      const srcChanged = lastSrcRef.current !== preferred
      if (srcChanged) {
        // The previous song's verdict is final before its replacement's
        // measurement starts, so the two can never overwrite each other.
        flushLoadSample()
        lastSrcRef.current = preferred
        songIdRef.current = songId
        candidatesRef.current = srcs
        candidateIndexRef.current = 0
        suppressLoadingRef.current = !shouldPlay
        clearStallTimer()
        clearRecoveryTimer()
        clearHiddenResume()
        stallFlagRef.current = false
        retryCountRef.current = 0
        recoveringRef.current = false
        endHandledRef.current = false
        loadingNewSourceRef.current = shouldPlay
        audio.src = preferred
        audio.load()
      } else if (shouldPlay && audio.error !== null) {
        // A refreshed signed stream can resolve to the same URL. If the media
        // element is still holding its previous error, explicitly reload that
        // URL before replaying it instead of calling play() on the failed load.
        clearStallTimer()
        clearRecoveryTimer()
        clearHiddenResume()
        retryCountRef.current = 0
        recoveringRef.current = false
        endHandledRef.current = false
        loadingNewSourceRef.current = true
        audio.src = preferred
        audio.load()
      } else if (shouldPlay) {
        // Explicit user play intent on the SAME URL (manual Retry after a
        // PLAY_FAILED, or replaying a paused song): grant one fresh bounded
        // budget. Without this, the hard ceiling from the previous failed
        // attempt would fail the replay instantly.
        retryCountRef.current = 0
        endHandledRef.current = false
        clearHiddenResume()
      }
      if (startAt != null && startAt > 0) {
        try {
          audio.currentTime = startAt
        } catch {
          // Not seekable yet — metadata is still loading.
        }
      }
      if (shouldPlay) {
        // Measuring starts here, not when the src was assigned: a track queued
        // while the player was paused would otherwise be scored on the time it
        // spent sitting idle, and one that is never played would report a
        // buffer timeout it never had. Reusing an existing measurement keeps
        // the stalls and the time-to-buffer across a pause/resume.
        if (loadMeasureRef.current === null) {
          loadMeasureRef.current = {
            songId,
            quality,
            startedAt: Date.now(),
            timeToBufferMs: null,
            stalls: 0,
          }
        }
        suppressLoadingRef.current = false
        userPausedRef.current = false
        shouldResumeRef.current = true
        pendingStartBufferRef.current = true
        bufferGuardDeadlineRef.current = Date.now() + BUFFER_GUARD_MAX_MS
        logApp('media.load', { songId, src: preferred, shouldPlay, candidateCount: srcs.length })
        const promise = audio.play()
        if (promise !== undefined && typeof promise.catch === 'function') {
          promise.catch((err: unknown) => {
            const isAbort =
              typeof DOMException !== 'undefined' &&
              err instanceof DOMException &&
              err.name === 'AbortError'
            if (isAbort && audio.paused && audio.error === null) {
              loadingNewSourceRef.current = false
              if (shouldResumeRef.current && !userPausedRef.current && document.hidden) {
                scheduleHiddenResume()
                return
              }
              handlersRef.current.onStatusChange('paused')
              return
            }
            // Mobile browsers may reject/interrupt play() while backgrounded.
            // Keep intent and let visibility/hidden retry resume instead of failing.
            if (shouldResumeRef.current && !userPausedRef.current && document.hidden) {
              loadingNewSourceRef.current = false
              scheduleHiddenResume()
              return
            }
            attemptRecovery()
          })
        }
        // Arm the initial-runway guard immediately. It must NOT depend on the
        // element ever firing `playing` — a stall that never reaches that event
        // (the Drive slow-trickle / thin-pulse case) would otherwise hold
        // "loading" forever, well past the BUFFER_GUARD_MAX_MS give-up.
        startBufferedStart()
        if (document.hidden) scheduleHiddenResume()
      } else if (srcChanged && !audio.paused) {
        // A deliberate paused load: report its pause normally.
        loadingNewSourceRef.current = false
        shouldResumeRef.current = false
        audio.pause()
      } else if (!shouldPlay) {
        shouldResumeRef.current = false
      }
    },
    [attemptRecovery, clearStallTimer, clearRecoveryTimer, startBufferedStart, flushLoadSample],
  )

  const clearSource = useCallback(() => {
    const audio = audioRef.current
    if (audio === null) return
    clearStallTimer()
    clearBufferGuard()
    clearRecoveryTimer()
    clearHiddenResume()
    flushLoadSample()
    stallFlagRef.current = false
    retryCountRef.current = 0
    recoveringRef.current = false
    endHandledRef.current = false
    userPausedRef.current = false
    loadingNewSourceRef.current = false
    shouldResumeRef.current = false
    lastSrcRef.current = null
    songIdRef.current = null
    candidatesRef.current = []
    candidateIndexRef.current = 0
    audio.removeAttribute('src')
    audio.load()
  }, [clearStallTimer, clearBufferGuard, clearRecoveryTimer, clearHiddenResume, flushLoadSample])

  const seekTo = useCallback((time: number) => {
    const audio = audioRef.current
    if (audio === null) return
    // Suppress loading UI while actively seeking – the audio element may fire
    // waiting/stalled events briefly during a seek, which otherwise would toggle
    // the loading spinner and cause a visual flicker.
    suppressLoadingRef.current = true
    clearBufferGuard()
    endHandledRef.current = false
    try {
      audio.currentTime = time
    } catch {
      // Ignore — nothing is loaded yet.
    }
    // Reset after a short grace period (500 ms) to re‑enable stall handling.
    setTimeout(() => {
      suppressLoadingRef.current = false
    }, 500)
  }, [clearBufferGuard])

  const pauseAudio = useCallback(() => {
    const audio = audioRef.current
    if (audio === null) return
    shouldResumeRef.current = false
    clearHiddenResume()
    if (!audio.paused) {
      userPausedRef.current = true
      audio.pause()
    }
  }, [clearHiddenResume])

  const setVolume = useCallback((volume: number, muted: boolean) => {
    const audio = audioRef.current
    if (audio === null) return
    audio.volume = volume
    audio.muted = muted
  }, [])

  /**
   * Called when the page becomes visible after being hidden (screen unlock,
   * tab switch back). Checks the audio element's actual state and recovers
   * from any missed events:
   *
   * - If the song ended (or is within {@link NEAR_END_THRESHOLD_S} of the
   *   end) while the page was hidden, the `ended` event may not have fired.
   *   Manually dispatch `onEnded` to trigger auto-advance.
   * - If the audio was paused by the browser due to background throttling
   *   (but playback was still intended), attempt `audio.play()`.
   *
   * `expectedPlaying` is the React player's intent. A user who paused before
   * hiding the app must stay paused when it returns; resuming in that case
   * also publishes a false "playing" state to the listening room.
   */
  const recoverFromBackground = useCallback((expectedPlaying: boolean) => {
    const shouldResume = expectedPlaying || (shouldResumeRef.current && !userPausedRef.current)
    if (!shouldResume) return
    const audio = audioRef.current
    if (audio === null) return
    // If a new source load was interrupted while hidden, retry playback.
    if (audio.readyState === 0 && lastSrcRef.current) {
      try { audio.load() } catch {}
    }
    if (loadingNewSourceRef.current && !lastSrcRef.current) return

    const duration = audio.duration
    const ended = audio.ended
    const nearEnd =
      Number.isFinite(duration) &&
      duration > 0 &&
      audio.currentTime >= duration - NEAR_END_THRESHOLD_S
    const atEnd = Number.isFinite(duration) && duration > 0 && audio.currentTime >= duration

    if (ended || atEnd || nearEnd) {
      handleEnded()
      return
    }

    if (audio.paused) {
      void audio.play().catch(() => {})
    }
  }, [handleEnded])

  return { audioRef, loadAndPlay, clearSource, seekTo, pauseAudio, setVolume, recoverFromBackground }
}
