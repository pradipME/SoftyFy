import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useReducer,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { useAudioPlayer } from '../hooks/useAudioPlayer'
import {
  AUDIO_CACHE,
  AUDIO_MAX_AGE_MS,
  CACHED_AT_HEADER,
} from '../lib/audioCache'
import { buildAudioCandidates, pickAudioSource, preferKnownGood } from '../lib/audioSources'
import { haptic } from '../lib/haptics'
import { isSlowConnection, logApp } from '../lib/mediaDebug'
import { getStreamUrl } from '../services/ytMusicApi'
import {
  loadPreferences,
  loadResumePositions,
  loadWorkingSources,
  removeResumePosition,
  safeStorage,
  savePreferences,
  saveResumePosition,
  saveWorkingSource,
  type ResumePositions,
} from '../lib/storage'
import type { Song } from '../types/song'
import {
  clamp,
  createInitialState,
  currentSongOf,
  nextPosition,
  playerReducer,
  type ActiveQuality,
  type PlaybackStatus,
  type RepeatMode,
  type StreamingQuality,
} from './playerReducer'

export type { PlaybackStatus, RepeatMode, StreamingQuality } from './playerReducer'

export interface PlayerApi {
  currentSong: Song | null
  /** Loaded source-order queue used by the existing playback engine. */
  queue: Song[]
  /** Remaining tracks in their current playback order (including shuffle). */
  upcomingSongs: Song[]
  status: PlaybackStatus
  currentTime: number
  duration: number
  volume: number
  muted: boolean
  shuffle: boolean
  repeat: RepeatMode
  error: string | null
  /** Quality tier (hq/lq) the current song was loaded at, set once at load. */
  currentQuality: ActiveQuality | null
  /** The "Streaming quality" setting: auto (measure) or a forced tier. */
  streamingQuality: StreamingQuality
  /** Changes the setting for the NEXT song; never reloads the current one. */
  setStreamingQuality: (quality: StreamingQuality) => void
  /** Plays `song` within `queue` (the queue is used for next/prev/auto-advance). */
  playSong: (song: Song, queue: Song[]) => void
  /** Increments whenever the user selects a song via `playSong`. */
  selectionEpoch: number
  togglePlay: () => void
  next: () => void
  previous: () => void
  seek: (time: number) => void
  setVolume: (volume: number) => void
  toggleMute: () => void
  toggleShuffle: () => void
  cycleRepeat: () => void
}

const PlayerContext = createContext<PlayerApi | null>(null)

const TIMEUPDATE_THROTTLE_MS = 250
const RESUME_PERSIST_INTERVAL_MS = 10_000
const RESUME_MIN_TIME = 15
const RESUME_MIN_DURATION = 60
const RESUME_MAX_AGE_MS = 30 * 24 * 60 * 60 * 1000 // 30 days
/** How long after a song change to hold off preloading the next one, so rapid
 *  skipping never competes with the active stream for bandwidth. */
const WARM_DELAY_MS = 10_000
/** On a fast connection, don't start warming until the current song is this
 *  close to its end. Slow connections trigger earlier (see warmNextSong). */
const WARM_NEAR_END_S = 20

export function PlayerProvider({ children }: { children: ReactNode }) {
  const [state, dispatch] = useReducer(playerReducer, undefined, () =>
    createInitialState(loadPreferences(safeStorage()) ?? {}),
  )
  const stateRef = useRef(state)
  stateRef.current = state

  // Resume-position store (trackId → { time, duration, updatedAt }).
  const resumePositionsRef = useRef<ResumePositions>(loadResumePositions(safeStorage()))
  const lastPersistRef = useRef(0)

  // Per-song "this URL played successfully" memory — repeat plays start on a
  // host that is known to work instead of re-battling a flaky one.
  const workingSourcesRef = useRef<Record<string, string>>(loadWorkingSources(safeStorage()))

  // Hidden element that preloads the upcoming song so auto-advance / next
  // starts from (service-worker) cache instead of a fresh network stall.
  const warmAudioRef = useRef<HTMLAudioElement | null>(null)
  const warmTargetRef = useRef('')
  const warmTimerRef = useRef<ReturnType<typeof setTimeout> | null>(null)
  const lastSongChangeRef = useRef(0)
  const lastWarmProbeRef = useRef(0)

  // Bumped on every user-initiated song selection (playSong). Lets the shell
  // react by opening the full Now Playing sheet — auto-advance and
  // next/previous do NOT bump it, so the sheet only opens from selection.
  const [selectionEpoch, setSelectionEpoch] = useState(0)

  const lastTimeUpdateRef = useRef(0)
  const resolvingStreamRef = useRef<string | null>(null)

  const onTimeUpdate = useCallback((time: number) => {
    const now = performance.now()
    if (now - lastTimeUpdateRef.current < TIMEUPDATE_THROTTLE_MS) return
    lastTimeUpdateRef.current = now
    dispatch({ type: 'SET_CURRENT_TIME', time })

    // Sub-throttled resume-position persistence (~every 10s).
    const s = stateRef.current
    if (now - lastPersistRef.current > RESUME_PERSIST_INTERVAL_MS) {
      lastPersistRef.current = now
      const song = currentSongOf(s)
      const duration = s.duration
      if (song !== null && duration > RESUME_MIN_DURATION && time > RESUME_MIN_TIME && time < duration - 10) {
        const positions = { ...resumePositionsRef.current }
        positions[song.id] = { time, duration, updatedAt: Date.now() }
        resumePositionsRef.current = positions
        saveResumePosition(safeStorage(), positions)
      }
    }
  }, [])

  const onDurationChange = useCallback((duration: number) => {
    dispatch({ type: 'SET_DURATION', duration })
  }, [])

  const onStatusChange = useCallback((status: PlaybackStatus) => {
    dispatch({ type: 'SET_STATUS', status })
  }, [])

  const onError = useCallback(() => {
    dispatch({ type: 'PLAY_FAILED' })
  }, [])

  // A song ended: clear its resume entry and let the reducer resolve the next
  // song (auto-advance, repeat, or stop). AUTO_NEXT (not NEXT) so the resolved
  // target always plays — the end-of-song `pause` event can flip status to
  // 'paused' right before `ended` is processed, and NEXT would then load the
  // next song without starting it. A subsequent play() on an ended element
  // restarts from the top.
  const onEnded = useCallback(() => {
    const song = currentSongOf(stateRef.current)
    if (song !== null) {
      resumePositionsRef.current = removeResumePosition(safeStorage(), resumePositionsRef.current, song.id)
    }
    dispatch({ type: 'AUTO_NEXT' })
  }, [])

  // Called by the audio hook when an automatic recovery attempt begins (stall
  // timeout or transient network error). Clears any stale error so the UI
  // shows the loading spinner instead of a dead error state.
  const onRecoveryStart = useCallback(() => {
    dispatch({ type: 'SET_STATUS', status: 'loading' })
  }, [])

  // Points the hidden preloader at the song that comes after `playOrder`
  // position `position` (respecting repeat). Returns the target song id used
  // for idempotency, or null when there is nothing / nobody to warm.
  const warmNextSong = useCallback(() => {
    const s = stateRef.current
    if (s.status !== 'playing') return
    if (Date.now() - lastSongChangeRef.current < WARM_DELAY_MS) return

    const el = warmAudioRef.current
    if (el === null) {
      warmAudioRef.current = typeof Audio !== 'undefined' ? new Audio() : null
    }
    const warmEl = warmAudioRef.current
    if (warmEl === null) return

    const target = nextPosition({ playOrder: s.playOrder, position: s.position, repeat: s.repeat })
    const warmSong = target === null
      ? null
      : s.queue[s.playOrder[target]] ?? null

    if (warmSong === null) {
      warmTargetRef.current = ''
      warmEl.removeAttribute('src')
      warmEl.load()
      return
    }

    // The warm preload must be pointed at the SAME tier the real load will use,
    // otherwise the "next" track is downloaded twice (once per tier).
    const choice = pickAudioSource(warmSong, stateRef.current.streamingQuality)
    const candidates = buildAudioCandidates(choice.src)
    const knownGood = workingSourcesRef.current[warmSong.id]
    const preferred = preferKnownGood(candidates, knownGood)[0]

    const targetKey = `${warmSong.id}:${preferred}`
    if (warmTargetRef.current === targetKey) return

    // Throttle the cache probe so a repeating miss doesn't re-fire on every
    // 250 ms timeupdate while playback is progressing.
    if (Date.now() - lastWarmProbeRef.current < 3000) return
    lastWarmProbeRef.current = Date.now()

    const slow = isSlowConnection()

    void (async () => {
      let cached = false
      try {
        const cache = await caches.open(AUDIO_CACHE)
        const match = await cache.match(preferred)
        if (match && match.ok) {
          const at = Number(match.headers.get(CACHED_AT_HEADER) || 0)
          cached = Date.now() - at < AUDIO_MAX_AGE_MS
        }
      } catch {
        // Cache API unavailable — the fallback below streams on advance.
      }

      if (warmTargetRef.current !== '' && warmTargetRef.current !== targetKey) return

      if (cached) {
        // Already cached: start the <audio> from cache so the next song begins
        // with data in hand. This never costs network bandwidth while playing.
        warmTargetRef.current = targetKey
        warmEl.preload = 'auto'
        warmEl.src = preferred
        logApp('warm.decide', {
          songId: warmSong.id,
          cached: true,
          slow,
          quality: choice.quality,
          qualityReason: choice.reason,
          action: 'cached',
        })
        return
      }

      if (slow) {
        // Slow cellular: preload the ONE upcoming track now so it downloads
        // ahead of reaching the buffer edge instead of stalling when the current
        // song ends. Exactly one next track — never more — and the service
        // worker's single-in-flight-fill rule aborts it the moment we skip.
        warmTargetRef.current = targetKey
        warmEl.preload = 'auto'
        warmEl.src = preferred
        logApp('warm.decide', {
          songId: warmSong.id,
          cached: false,
          slow,
          quality: choice.quality,
          qualityReason: choice.reason,
          action: 'network-warm',
        })
        return
      }

      // Fast network + miss: starting a full-file background download of the
      // next track would compete with the live stream for bandwidth. Leave the
      // target unclaimed so a later pass (once the file is actually in cache)
      // can still warm it cheaply.
      warmTargetRef.current = ''
      warmEl.removeAttribute('src')
      warmEl.load()
      logApp('warm.decide', {
        songId: warmSong.id,
        cached: false,
        slow,
        quality: choice.quality,
        qualityReason: choice.reason,
        action: 'defer',
      })
    })()
  }, [])

  // Network-aware warm trigger point: on a slow connection start the next-track
  // preload at ~50% of the current song so it has real lead time before the
  // buffer edge; on a fast connection wait until the last few seconds. Fires
  // off the throttled timeupdate (250 ms) so warmNextSong's own probes are the
  // only cost, and it is idempotent per target.
  useEffect(() => {
    const s = stateRef.current
    if (s.status !== 'playing' || s.duration <= 0) return
    const threshold = isSlowConnection() ? 0.5 : 1
    const reached =
      threshold === 1 ? s.currentTime >= s.duration - WARM_NEAR_END_S : s.currentTime / s.duration >= threshold
    if (reached) warmNextSong()
  }, [state.currentTime, state.status, state.duration, warmNextSong])

  // A source became playable — remember the winning URL and start preloading
  // the next song so the buffering experience stays smooth.
  const onSourceReady = useCallback(
    (songId: string, src: string) => {
      if (buildAudioCandidates(src).length > 1) {
        const sources = { ...workingSourcesRef.current, [songId]: src }
        workingSourcesRef.current = sources
        saveWorkingSource(safeStorage(), sources)
      }
      warmNextSong()
    },
    [warmNextSong],
  )

  const {
    loadAndPlay,
    clearSource,
    seekTo,
    pauseAudio,
    setVolume: applyVolume,
    recoverFromBackground,
  } = useAudioPlayer({
    onTimeUpdate,
    onDurationChange,
    onStatusChange,
    onError,
    onEnded,
    onRecoveryStart,
    onSourceReady,
  })

  const playSong = useCallback((song: Song, queue: Song[]) => {
    const current = currentSongOf(stateRef.current)
    // Same already-resolved song: just resume/toggle via PLAY.
    if (current?.id === song.id && current.audioSrc) {
      dispatch({ type: 'PLAY' })
      setSelectionEpoch((epoch) => epoch + 1)
      return
    }
    // Same unresolved song already loading: avoid restarting resolution.
    if (current?.id === song.id && !current.audioSrc && stateRef.current.status === 'loading') {
      setSelectionEpoch((epoch) => epoch + 1)
      return
    }

    const startIndex = queue.findIndex((s) => s.id === song.id)
    if (startIndex < 0) return

    // Look up saved resume position for this song.
    let startAt: number | undefined
    const saved = resumePositionsRef.current[song.id]
    if (saved) {
      const isFresh = Date.now() - saved.updatedAt < RESUME_MAX_AGE_MS
      if (isFresh && saved.time > RESUME_MIN_TIME && saved.duration > RESUME_MIN_DURATION) {
        startAt = saved.time
      }
    }
    // Select the song immediately so UI shows loading on the clicked song.
    // Unresolved YouTube tracks are resolved by the play-effect below.
    dispatch({ type: 'PLAY_SONG', queue, startIndex, startAt })
    setSelectionEpoch((epoch) => epoch + 1)
  }, [])

  const togglePlay = useCallback(() => {
    if (currentSongOf(stateRef.current) === null) return
    if (stateRef.current.status === 'playing') {
      dispatch({ type: 'PAUSE' })
      haptic(12)
    } else {
      dispatch({ type: 'PLAY' })
      haptic(8)
    }
  }, [])

  const next = useCallback(() => {
    dispatch({ type: 'NEXT' })
    haptic([8, 40, 8])
  }, [])

  const previous = useCallback(() => {
    dispatch({ type: 'PREVIOUS', currentTime: stateRef.current.currentTime })
    haptic([8, 40, 8])
  }, [])

  const seek = useCallback(
    (time: number) => {
      const s = stateRef.current
      const target = clamp(time, 0, Math.max(0, s.duration))
      seekTo(target)
      dispatch({ type: 'SEEK', time: target })
      haptic(4)
    },
    [seekTo],
  )

  const setVolume = useCallback((volume: number) => {
    dispatch({ type: 'SET_VOLUME', volume })
  }, [])

  const toggleMute = useCallback(() => {
    dispatch({ type: 'TOGGLE_MUTE' })
  }, [])

  const toggleShuffle = useCallback(() => {
    dispatch({ type: 'TOGGLE_SHUFFLE' })
  }, [])

  const cycleRepeat = useCallback(() => {
    dispatch({ type: 'CYCLE_REPEAT' })
  }, [])

  const setStreamingQuality = useCallback((quality: StreamingQuality) => {
    dispatch({ type: 'SET_STREAMING_QUALITY', quality })
  }, [])

  // The single song-load pipeline: load a source only when the song id changes
  // and consume the one-shot play intent (so play() runs at most once per
  // transition).
  const { queue, playOrder, position, playIntent } = state
  useEffect(() => {
    const song = currentSongOf({ queue, playOrder, position })
    if (warmTimerRef.current !== null) {
      clearTimeout(warmTimerRef.current)
      warmTimerRef.current = null
    }
    if (song === null) {
      clearSource()
      dispatch({ type: 'SET_QUALITY', quality: null })
      return
    }
    if (playIntent !== null && !song.audioSrc && song.source === 'youtube' && song.videoId) {
      // Resolve on-demand (covers direct selection and next/prev/auto-advance into an unresolved YT item).
      if (resolvingStreamRef.current !== song.id) {
        resolvingStreamRef.current = song.id
        void (async () => {
          try {
            const streamUrl = await getStreamUrl(song.videoId!)
            if (resolvingStreamRef.current !== song.id) return
            const currentNow = currentSongOf(stateRef.current)
            if (currentNow?.id !== song.id) return

            const patchedQueue = queue.map((item) =>
              item.id === song.id ? { ...item, audioSrc: streamUrl, audioSrcLQ: streamUrl } : item,
            )
            const startIndex = playOrder[position] ?? queue.findIndex((item) => item.id === song.id)
            if (startIndex < 0) {
              dispatch({ type: 'PLAY_FAILED' })
              return
            }
            dispatch({ type: 'PLAY_SONG', queue: patchedQueue, startIndex })
          } catch (error) {
            if (resolvingStreamRef.current !== song.id) return
            const currentNow = currentSongOf(stateRef.current)
            if (currentNow?.id !== song.id) return
            console.error('[Player] Failed to resolve YouTube stream URL', error)
            dispatch({ type: 'PLAY_FAILED' })
          } finally {
            if (resolvingStreamRef.current === song.id) resolvingStreamRef.current = null
          }
        })()
      }
      dispatch({ type: 'SET_STATUS', status: 'loading' })
      return
    }
    lastSongChangeRef.current = Date.now()
    // Read through the ref on purpose: the preference is deliberately NOT a
    // dependency of this effect, so changing "Streaming quality" applies to the
    // next song and never reloads (or mid-stream swaps) the one already playing.
    const preference = stateRef.current.streamingQuality
    const choice = pickAudioSource(song, preference)
    dispatch({
      type: 'SET_QUALITY',
      quality: { quality: choice.quality, reason: choice.reason },
    })
    const candidates = buildAudioCandidates(choice.src)
    const orderedCandidates = preferKnownGood(
      candidates,
      workingSourcesRef.current[song.id],
    )
    loadAndPlay(song.id, orderedCandidates, playIntent?.startAt ?? null, playIntent !== null, choice.quality)
    if (playIntent !== null) {
      logApp('song.start', {
        songId: song.id,
        title: song.title,
        candidateCount: orderedCandidates.length,
        slow: isSlowConnection(),
        quality: choice.quality,
        qualityReason: choice.reason,
        preference,
        src: choice.src,
      })
      dispatch({ type: 'CONSUME_PLAY_INTENT' })
    }
    warmTimerRef.current = setTimeout(() => {
      warmTimerRef.current = null
      warmNextSong()
    }, WARM_DELAY_MS)
  }, [queue, playOrder, position, playIntent, loadAndPlay, clearSource, warmNextSong])

  // Pause the real <audio> element whenever the reducer resolves to a paused
  // state (user pause, or next/previous that must stay stopped). The load
  // pipeline above only reacts to queue/position/intent changes, so without
  // this the element keeps playing while the UI reports paused.
  useEffect(() => {
    if (state.status === 'paused') pauseAudio()
  }, [state.status, pauseAudio])

  // Keep the audio element in sync with the volume settings.
  useEffect(() => {
    applyVolume(state.volume, state.muted)
  }, [state.volume, state.muted, applyVolume])

  // Persist playback preferences across sessions.
  useEffect(() => {
    savePreferences(
      {
        volume: state.volume,
        muted: state.muted,
        repeat: state.repeat,
        shuffle: state.shuffle,
        streamingQuality: state.streamingQuality,
      },
      safeStorage(),
    )
  }, [state.volume, state.muted, state.repeat, state.shuffle, state.streamingQuality])

  // Persist resume position immediately on pause (covers the "close app while paused" case).
  useEffect(() => {
    const s = stateRef.current
    if (s.status !== 'paused') return
    const song = currentSongOf(s)
    const { duration, currentTime } = s
    if (song !== null && duration > RESUME_MIN_DURATION && currentTime > RESUME_MIN_TIME && currentTime < duration - 10) {
      const positions = { ...resumePositionsRef.current }
      positions[song.id] = { time: currentTime, duration, updatedAt: Date.now() }
      resumePositionsRef.current = positions
      saveResumePosition(safeStorage(), positions)
    }
  }, [])

  // Persist resume position on pagehide (browser tab close / navigation).
  useEffect(() => {
    const onPageHide = () => {
      const s = stateRef.current
      const song = currentSongOf(s)
      const { duration, currentTime } = s
      if (song !== null && duration > RESUME_MIN_DURATION && currentTime > RESUME_MIN_TIME && currentTime < duration - 10) {
        const positions = { ...resumePositionsRef.current }
        positions[song.id] = { time: currentTime, duration, updatedAt: Date.now() }
        resumePositionsRef.current = positions
        saveResumePosition(safeStorage(), positions)
      }
    }
    window.addEventListener('pagehide', onPageHide)
    return () => window.removeEventListener('pagehide', onPageHide)
  }, [])

  // Release the hidden next-song preloader on unmount.
  useEffect(() => {
    return () => {
      if (warmTimerRef.current !== null) clearTimeout(warmTimerRef.current)
      const el = warmAudioRef.current
      if (el) {
        el.pause()
        el.removeAttribute('src')
        el.load()
      }
    }
  }, [])

  const currentSong = currentSongOf(state)
  const upcomingSongs = useMemo(
    () => {
      const orderedIndices = state.repeat === 'one'
        ? [state.playOrder[state.position]].filter((index): index is number => index !== undefined)
        : state.repeat === 'all' && state.position >= 0
          ? [...state.playOrder.slice(state.position + 1), ...state.playOrder.slice(0, state.position)]
          : state.playOrder.slice(state.position + 1)
      return orderedIndices.map((index) => state.queue[index]).filter((song): song is Song => song !== undefined)
    },
    [state.playOrder, state.position, state.queue, state.repeat],
  )

  // Media Session API — lockscreen / OS media controls where available.
  // Every handler delegates to the exact same functions the in-app buttons
  // use (togglePlay/previous/next/seek), so there is no duplicated logic.
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return
    const ms = navigator.mediaSession
    const seekBy = (offsetSeconds: number) => {
      seek(stateRef.current.currentTime + offsetSeconds)
    }
    ms.setActionHandler('play', () => togglePlay())
    ms.setActionHandler('pause', () => togglePlay())
    ms.setActionHandler('previoustrack', () => previous())
    ms.setActionHandler('nexttrack', () => next())
    ms.setActionHandler('seekbackward', (details) => seekBy(-(details.seekOffset ?? 10)))
    ms.setActionHandler('seekforward', (details) => seekBy(details.seekOffset ?? 10))
    ms.setActionHandler('seekto', (details) => {
      if (details.seekTime !== undefined) seek(details.seekTime)
    })
    return () => {
      ms.setActionHandler('play', null)
      ms.setActionHandler('pause', null)
      ms.setActionHandler('previoustrack', null)
      ms.setActionHandler('nexttrack', null)
      ms.setActionHandler('seekbackward', null)
      ms.setActionHandler('seekforward', null)
      ms.setActionHandler('seekto', null)
    }
  }, [togglePlay, previous, next, seek])

  // Keep the OS metadata in sync with the current song. Artwork `src` is
  // resolved to an absolute URL — some browsers ignore relative paths here.
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return
    const ms = navigator.mediaSession
    if (currentSong === null) {
      ms.metadata = null
      return
    }
    let artworkSrc = currentSong.coverSrc
    try {
      artworkSrc = new URL(currentSong.coverSrc, window.location.origin).href
    } catch {
      // Fall back to the raw path if resolution ever fails.
    }
    ms.metadata = new MediaMetadata({
      title: currentSong.title,
      artist: currentSong.artist,
      album: currentSong.album ?? '',
      artwork: [
        { src: artworkSrc, sizes: '96x96', type: 'image/jpeg' },
        { src: artworkSrc, sizes: '256x256', type: 'image/jpeg' },
        { src: artworkSrc, sizes: '512x512', type: 'image/jpeg' },
      ],
    })
  }, [currentSong])

  // Reflect playback state for browsers using the Media Session API
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return
    const ms = navigator.mediaSession
    if (currentSong === null) {
      ms.playbackState = 'none'
      return
    }
    ms.playbackState =
      state.status === 'playing' || state.status === 'loading' ? 'playing' : 'paused'
  }, [state.status, currentSong])

  // Keep the browser/OS media UI seekbar in step with real playback so the
  // lock-screen / notification scrubbing position never drifts.
  useEffect(() => {
    if (typeof navigator === 'undefined' || !('mediaSession' in navigator)) return
    const ms = navigator.mediaSession
    if (typeof ms.setPositionState !== 'function') return
    const s = stateRef.current
    const duration = s.duration > 0 ? s.duration : (currentSong?.durationSec ?? 0)
    if (duration <= 0) return
    ms.setPositionState({
      duration,
      position: Math.max(0, Math.min(s.currentTime, duration)),
      playbackRate: 1,
    })
  }, [state.status, state.currentTime, state.duration, currentSong])


  // Global keyboard shortcuts (Space, arrows, M) — ignored while typing.
  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      const target = event.target
      if (target instanceof HTMLElement) {
        const tag = target.tagName
        if (
          tag === 'INPUT' ||
          tag === 'TEXTAREA' ||
          tag === 'SELECT' ||
          tag === 'BUTTON' ||
          tag === 'A' ||
          target.isContentEditable
        ) {
          return
        }
      }
      if (event.code === 'Space') {
        event.preventDefault()
        togglePlay()
      } else if (event.code === 'ArrowRight') {
        event.preventDefault()
        seek(stateRef.current.currentTime + 5)
      } else if (event.code === 'ArrowLeft') {
        event.preventDefault()
        seek(stateRef.current.currentTime - 5)
      } else if (event.key.toLowerCase() === 'm') {
        toggleMute()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [togglePlay, seek, toggleMute])

  // Recover from missed playback events when the page becomes visible again.
  // Mobile browsers suspend JavaScript timers and may skip/delay the native
  // `ended` event when the screen is locked or the tab is backgrounded, even
  // though the <audio> element keeps playing.  When the user returns, we check
  // whether the song ended (or is essentially at the end) and manually trigger
  // auto-advance, or resume playback if the browser paused the element.
  useEffect(() => {
    const onVisibilityChange = () => {
      if (document.hidden) return
      recoverFromBackground()
    }
    document.addEventListener('visibilitychange', onVisibilityChange)
    return () => document.removeEventListener('visibilitychange', onVisibilityChange)
  }, [recoverFromBackground])

  const api = useMemo<PlayerApi>(
    () => ({
      currentSong,
      queue: state.queue,
      upcomingSongs,
      status: state.status,
      currentTime: state.currentTime,
      duration: state.duration,
      volume: state.volume,
      muted: state.muted,
      shuffle: state.shuffle,
      repeat: state.repeat,
      error: state.error,
      currentQuality: state.currentQuality,
      streamingQuality: state.streamingQuality,
      setStreamingQuality,
      playSong,
      selectionEpoch,
      togglePlay,
      next,
      previous,
      seek,
      setVolume,
      toggleMute,
      toggleShuffle,
      cycleRepeat,
    }),
    [
      currentSong,
      state.queue,
      upcomingSongs,
      state.status,
      state.currentTime,
      state.duration,
      state.volume,
      state.muted,
      state.shuffle,
      state.repeat,
      state.error,
      state.currentQuality,
      state.streamingQuality,
      setStreamingQuality,
      playSong,
      selectionEpoch,
      togglePlay,
      next,
      previous,
      seek,
      setVolume,
      toggleMute,
      toggleShuffle,
      cycleRepeat,
    ],
  )

  return <PlayerContext.Provider value={api}>{children}</PlayerContext.Provider>
}

export function usePlayer(): PlayerApi {
  const api = useContext(PlayerContext)
  if (api === null) throw new Error('usePlayer must be used within a PlayerProvider')
  return api
}
