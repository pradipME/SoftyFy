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
import { getRadio, getStreamVariants, type StreamVariants } from '../services/ytMusicApi'
import {
  loadPreferences,
  loadWorkingSources,
  safeStorage,
  savePreferences,
  saveWorkingSource,
} from '../lib/storage'
import type { Song } from '../types/song'
import {
  clamp,
  createInitialState,
  currentSongOf,
  nextPosition,
  playerReducer,
  type ActiveQuality,
  type PlaybackQueueMode,
  type PlaybackStatus,
  type RepeatMode,
  type StreamingQuality,
} from './playerReducer'

export type { PlaybackQueueMode, PlaybackStatus, RepeatMode, StreamingQuality } from './playerReducer'

export interface PlayerApi {
  currentSong: Song | null
  /** Loaded source-order queue used by the existing playback engine. */
  queue: Song[]
  /** Remaining tracks in their current playback order (including shuffle). */
  upcomingSongs: Song[]
  status: PlaybackStatus
  /** Intended playback state, including tracks whose stream is still loading. */
  playbackIntent: boolean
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
  playSong: (
    song: Song,
    queue: Song[],
    mode?: PlaybackQueueMode,
    options?: { startAt?: number | null; autoplay?: boolean; forceQueue?: boolean },
  ) => void
  /** Increments whenever the user selects a song via `playSong`. */
  selectionEpoch: number
  togglePlay: () => void
  pause: () => void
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
/** How long after a song change to hold off preloading the next one, so rapid
 *  skipping never competes with the active stream for bandwidth. */
const WARM_DELAY_MS = 10_000
/** On a fast connection, don't start warming until the current song is this
 *  close to its end. Slow connections trigger earlier (see warmNextSong). */
const WARM_NEAR_END_S = 20
const STREAM_LOOKUP_RETRY_DELAYS_MS = [450, 1100]
const STREAM_URL_CACHE_MS = 15 * 60 * 1000
const MAX_STREAM_REFRESH_ATTEMPTS = 2

/** A few bounded retries cover transient tunnel/backend extraction failures. */
async function getStreamVariantsWithRetry(videoId: string): Promise<StreamVariants> {
  for (let attempt = 0; ; attempt += 1) {
    try {
      return await getStreamVariants(videoId)
    } catch (error) {
      const delay = STREAM_LOOKUP_RETRY_DELAYS_MS[attempt]
      if (delay === undefined) throw error
      await new Promise<void>((resolve) => window.setTimeout(resolve, delay))
    }
  }
}

export function PlayerProvider({ children }: { children: ReactNode }) {
  const [state, dispatch] = useReducer(playerReducer, undefined, () =>
    createInitialState(loadPreferences(safeStorage()) ?? {}),
  )
  const stateRef = useRef(state)
  stateRef.current = state
  const playbackQueueModeRef = useRef<PlaybackQueueMode>('sequential')
  const radioRequestForSongRef = useRef<string | null>(null)
  const radioRequestGenerationRef = useRef(0)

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
  const streamRefreshAttemptsRef = useRef({ songId: '', attempts: 0 })
  const streamUrlCacheRef = useRef(new Map<string, { variants: StreamVariants; expiresAt: number }>())
  const streamUrlRequestsRef = useRef(new Map<string, Promise<StreamVariants>>())

  const resolveSongStreamVariants = useCallback((song: Song, forceRefresh = false): Promise<StreamVariants> => {
    if (!song.videoId) return Promise.reject(new Error('This song has no video ID.'))
    // The same YouTube video can arrive under different app song IDs (search,
    // artist profile, room queue), so share the short-lived lookup by video ID.
    const cacheKey = song.videoId
    const cached = streamUrlCacheRef.current.get(cacheKey)
    if (!forceRefresh && cached && cached.expiresAt > Date.now()) return Promise.resolve(cached.variants)
    const pending = streamUrlRequestsRef.current.get(cacheKey)
    if (pending) return pending

    const request = getStreamVariantsWithRetry(song.videoId)
      .then((variants) => {
        const now = Date.now()
        let expiresAt = now + STREAM_URL_CACHE_MS
        for (const url of new Set([variants.high, variants.low])) {
          try {
            // yt-dlp stream URLs carry their own expiry. Keep both variants
            // only until the first signed URL is close to expiring.
            const streamExpiry = Number(new URL(url).searchParams.get('expire')) * 1000
            if (Number.isFinite(streamExpiry) && streamExpiry > 0) {
              expiresAt = Math.min(expiresAt, streamExpiry - 30_000)
            }
          } catch {
            // Some stream hosts do not expose an expiry query parameter.
          }
        }
        if (expiresAt > now) streamUrlCacheRef.current.set(cacheKey, { variants, expiresAt })
        while (streamUrlCacheRef.current.size > 32) {
          const oldestKey = streamUrlCacheRef.current.keys().next().value
          if (oldestKey === undefined) break
          streamUrlCacheRef.current.delete(oldestKey)
        }
        return variants
      })
      .finally(() => streamUrlRequestsRef.current.delete(cacheKey))
    streamUrlRequestsRef.current.set(cacheKey, request)
    return request
  }, [])

  const onTimeUpdate = useCallback((time: number) => {
    const now = performance.now()
    if (now - lastTimeUpdateRef.current < TIMEUPDATE_THROTTLE_MS) return
    lastTimeUpdateRef.current = now
    dispatch({ type: 'SET_CURRENT_TIME', time })
  }, [])

  const onDurationChange = useCallback((duration: number) => {
    dispatch({ type: 'SET_DURATION', duration })
  }, [])

  const onStatusChange = useCallback((status: PlaybackStatus) => {
    dispatch({ type: 'SET_STATUS', status })
  }, [])

  const onError = useCallback(() => {
    const song = currentSongOf(stateRef.current)
    if (song?.videoId) {
      if (streamRefreshAttemptsRef.current.songId !== song.id) {
        streamRefreshAttemptsRef.current = { songId: song.id, attempts: 0 }
      }
      if (streamRefreshAttemptsRef.current.attempts >= MAX_STREAM_REFRESH_ATTEMPTS) {
        dispatch({ type: 'PLAY_FAILED' })
        return
      }
      streamRefreshAttemptsRef.current.attempts += 1
      const refreshAttempt = streamRefreshAttemptsRef.current.attempts
      const startAt = stateRef.current.currentTime > 3 ? stateRef.current.currentTime : null
      dispatch({ type: 'SET_STATUS', status: 'loading' })
      void resolveSongStreamVariants(song, true)
        .then((streams) => {
          const latest = stateRef.current
          if (currentSongOf(latest)?.id !== song.id) return
          logApp('player.stream-refresh', { songId: song.id, attempt: refreshAttempt, result: 'resolved' })
          dispatch({
            type: 'REFRESH_STREAM',
            songId: song.id,
            streamUrl: streams.high,
            streamUrlLQ: streams.low,
            startAt,
          })
        })
        .catch((error: unknown) => {
          if (currentSongOf(stateRef.current)?.id !== song.id) return
          console.warn('[Player] Fresh YouTube stream URL failed', error)
          logApp('player.stream-refresh', { songId: song.id, attempt: refreshAttempt, result: 'failed' })
          dispatch({ type: 'PLAY_FAILED' })
        })
      return
    }
    dispatch({ type: 'PLAY_FAILED' })
  }, [resolveSongStreamVariants])

  // A song ended: let the reducer resolve the next song (auto-advance, repeat,
  // or stop). AUTO_NEXT (not NEXT) so the resolved
  // target always plays — the end-of-song `pause` event can flip status to
  // 'paused' right before `ended` is processed, and NEXT would then load the
  // next song without starting it. A subsequent play() on an ended element
  // restarts from the top.
  const onEnded = useCallback(() => {
    const song = currentSongOf(stateRef.current)
    if (song !== null) {
      if (streamRefreshAttemptsRef.current.songId === song.id) {
        streamRefreshAttemptsRef.current = { songId: '', attempts: 0 }
      }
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

    const pendingKey = `pending:${warmSong.id}`
    if (warmTargetRef.current === pendingKey) return
    const previousTargetKey = warmTargetRef.current

    // Throttle the cache probe so a repeating miss doesn't re-fire on every
    // 250 ms timeupdate while playback is progressing.
    if (Date.now() - lastWarmProbeRef.current < 3000) return
    lastWarmProbeRef.current = Date.now()

    const slow = isSlowConnection()
    warmTargetRef.current = pendingKey

    void (async () => {
      try {
        // YouTube queue items start without a direct audio URL. Resolve the next
        // track before the current one ends so screen-off auto-advance does not
        // need to begin with a cold backend lookup.
        const streams = !warmSong.audioSrc && warmSong.videoId
          ? await resolveSongStreamVariants(warmSong)
          : null
        const latest = stateRef.current
        const latestTarget = nextPosition({ playOrder: latest.playOrder, position: latest.position, repeat: latest.repeat })
        const latestSong = latestTarget === null ? null : latest.queue[latest.playOrder[latestTarget]] ?? null
        if (latest.status !== 'playing' || latestSong?.id !== warmSong.id) {
          if (warmTargetRef.current === pendingKey) warmTargetRef.current = ''
          return
        }

        const playableSong = streams
          ? { ...warmSong, audioSrc: streams.high, audioSrcLQ: streams.low }
          : warmSong
        // Match the tier the actual next-song load will pick for the current
        // network and quality setting.
        const choice = pickAudioSource(playableSong, latest.streamingQuality)
        const candidates = buildAudioCandidates(choice.src)
        const knownGood = workingSourcesRef.current[warmSong.id]
        const preferred = preferKnownGood(candidates, knownGood)[0]
        const targetKey = `${warmSong.id}:${preferred}`

        if (warmTargetRef.current !== pendingKey) return
        if (previousTargetKey === targetKey) {
          warmTargetRef.current = targetKey
          return
        }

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

        if (warmTargetRef.current !== pendingKey) return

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
          // Slow cellular: preload the ONE upcoming track now so it has real
          // lead time before the current song ends. The service worker's
          // single-in-flight-fill rule aborts this if the user skips.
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

        // Fast network + miss: resolving the stream URL is already cached for
        // auto-advance. Skip a competing full-file download here.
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
      } catch (error) {
        if (warmTargetRef.current === pendingKey) warmTargetRef.current = ''
        logApp('warm.resolve', { songId: warmSong.id, result: 'failed', error: String(error) })
      }
    })()
  }, [resolveSongStreamVariants])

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

  const requestRelatedQueue = useCallback((song: Song) => {
    if (song.source !== 'youtube' || !song.videoId || radioRequestForSongRef.current === song.id) return
    const requestGeneration = ++radioRequestGenerationRef.current
    radioRequestForSongRef.current = song.id

    void getRadio(song.videoId)
      .then((recommendations) => {
        if (requestGeneration !== radioRequestGenerationRef.current) return
        if (playbackQueueModeRef.current !== 'recommendations') return
        const current = currentSongOf(stateRef.current)
        if (current?.id !== song.id) return

        const existingIds = new Set(stateRef.current.queue.map((item) => item.id))
        const newRecommendations = recommendations
          .filter((item) => item.id !== song.id && !existingIds.has(item.id))
          .slice(0, 40)
        if (newRecommendations.length > 0) {
          dispatch({ type: 'APPEND_QUEUE', songs: newRecommendations })
        }
        logApp('radio.queue', {
          songId: song.id,
          received: recommendations.length,
          appended: newRecommendations.length,
        })
      })
      .catch((error: unknown) => {
        if (radioRequestForSongRef.current === song.id) radioRequestForSongRef.current = null
        console.warn('[Player] Could not load related songs', error)
      })
  }, [])

  const playSong = useCallback((
    song: Song,
    queue: Song[],
    mode: PlaybackQueueMode = 'sequential',
    options?: { startAt?: number | null; autoplay?: boolean; forceQueue?: boolean },
  ) => {
    const current = currentSongOf(stateRef.current)
    const modeChanged = playbackQueueModeRef.current !== mode
    if (modeChanged) {
      radioRequestGenerationRef.current += 1
      radioRequestForSongRef.current = null
    }
    playbackQueueModeRef.current = mode

    if (mode === 'recommendations' && modeChanged && current?.id === song.id) {
      dispatch({ type: 'RESET_QUEUE_TO_CURRENT' })
    }

    // Same already-resolved song: just resume/toggle via PLAY.
    if (!options?.forceQueue && current?.id === song.id && current.audioSrc) {
      if (options?.startAt !== undefined && options.startAt !== null) {
        const target = clamp(options.startAt, 0, Math.max(0, stateRef.current.duration))
        seekTo(target)
        dispatch({ type: 'SEEK', time: target })
      }
      if (options?.autoplay === false) dispatch({ type: 'PAUSE' })
      else dispatch({ type: 'PLAY' })
      setSelectionEpoch((epoch) => epoch + 1)
      if (mode === 'recommendations') requestRelatedQueue(song)
      return
    }
    // Same unresolved song already loading: avoid restarting resolution.
    if (!options?.forceQueue && current?.id === song.id && !current.audioSrc && stateRef.current.status === 'loading') {
      if (options?.autoplay !== undefined) {
        dispatch({ type: 'SET_PLAY_INTENT_AUTOPLAY', autoplay: options.autoplay })
      }
      setSelectionEpoch((epoch) => epoch + 1)
      if (mode === 'recommendations') requestRelatedQueue(song)
      return
    }

    const activeQueue = mode === 'recommendations' ? [song] : queue
    const startIndex = activeQueue.findIndex((s) => s.id === song.id)
    if (startIndex < 0) return
    if (streamRefreshAttemptsRef.current.songId === song.id) {
      streamRefreshAttemptsRef.current = { songId: '', attempts: 0 }
    }

    // Select the song immediately so UI shows loading on the clicked song.
    // Unresolved YouTube tracks are resolved by the play-effect below.
    dispatch({
      type: 'PLAY_SONG',
      queue: activeQueue,
      startIndex,
      startAt: options?.startAt ?? null,
      ...(options?.autoplay === undefined ? {} : { autoplay: options.autoplay }),
    })
    setSelectionEpoch((epoch) => epoch + 1)
    if (mode === 'recommendations') requestRelatedQueue(song)
  }, [requestRelatedQueue, seekTo])

  const togglePlay = useCallback(() => {
    const currentState = stateRef.current
    if (currentSongOf(currentState) === null) return
    const intendsToPlay = currentState.status === 'playing'
      || (currentState.status === 'loading' && currentState.playIntent?.autoplay !== false)

    if (intendsToPlay) {
      if (currentState.status === 'loading' && currentState.playIntent !== null) {
        dispatch({ type: 'SET_PLAY_INTENT_AUTOPLAY', autoplay: false })
      } else {
        dispatch({ type: 'PAUSE' })
      }
      haptic(12)
    } else {
      const current = currentSongOf(currentState)
      if (currentState.status === 'error' && current?.id === streamRefreshAttemptsRef.current.songId) {
        streamRefreshAttemptsRef.current = { songId: '', attempts: 0 }
      }
      dispatch({ type: 'PLAY' })
      haptic(8)
    }
  }, [])

  const pause = useCallback(() => {
    if (currentSongOf(stateRef.current) === null) return
    if (stateRef.current.status === 'loading' && stateRef.current.playIntent !== null) {
      dispatch({ type: 'SET_PLAY_INTENT_AUTOPLAY', autoplay: false })
      return
    }
    dispatch({ type: 'PAUSE' })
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
            const streams = await resolveSongStreamVariants(song)
            if (resolvingStreamRef.current !== song.id) return
            const currentNow = currentSongOf(stateRef.current)
            if (currentNow?.id !== song.id) return

            // Resolve only the selected track in place. Re-dispatching PLAY_SONG
            // here can overwrite a related queue that arrived while the stream
            // URL was resolving, leaving Next with only the current song.
            dispatch({
              type: 'REFRESH_STREAM',
              songId: song.id,
              streamUrl: streams.high,
              streamUrlLQ: streams.low,
              startAt: stateRef.current.playIntent?.startAt ?? null,
            })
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
    const shouldAutoplay = playIntent !== null && playIntent.autoplay !== false
    loadAndPlay(song.id, orderedCandidates, playIntent?.startAt ?? null, shouldAutoplay, choice.quality)
    if (playIntent !== null) {
      if (shouldAutoplay) {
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
      } else {
        dispatch({ type: 'SET_STATUS', status: 'paused' })
      }
      dispatch({ type: 'CONSUME_PLAY_INTENT' })
    }
    warmTimerRef.current = setTimeout(() => {
      warmTimerRef.current = null
      warmNextSong()
    }, WARM_DELAY_MS)
  }, [queue, playOrder, position, playIntent, loadAndPlay, clearSource, warmNextSong, resolveSongStreamVariants])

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

  // Resolve only the next song's short-lived stream URL while the current song
  // plays. This is metadata work (no audio download), so the next track can
  // start without waiting for yt-dlp when either listener presses Next.
  useEffect(() => {
    const nextSong = upcomingSongs[0]
    if (state.status !== 'playing' || !nextSong) return
    warmNextSong()
  }, [state.status, upcomingSongs, warmNextSong])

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
    const recover = () => {
      if (document.hidden) return
      const s = stateRef.current
      const expectedPlaying = s.status === 'playing'
        || (s.status === 'loading' && s.playIntent !== null && s.playIntent.autoplay !== false)
      recoverFromBackground(expectedPlaying)
    }
    document.addEventListener('visibilitychange', recover)
    window.addEventListener('focus', recover)
    window.addEventListener('pageshow', recover)
    return () => {
      document.removeEventListener('visibilitychange', recover)
      window.removeEventListener('focus', recover)
      window.removeEventListener('pageshow', recover)
    }
  }, [recoverFromBackground])

  const api = useMemo<PlayerApi>(
    () => ({
      currentSong,
      queue: state.queue,
      upcomingSongs,
      status: state.status,
      playbackIntent: state.status === 'playing'
        || (state.status === 'loading' && state.playIntent?.autoplay !== false),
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
      pause,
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
      state.playIntent,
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
      pause,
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
