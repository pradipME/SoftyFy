import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from 'react'
import { usePlayer } from './PlayerContext'
import {
  createListeningRoom,
  fetchListeningRoom,
  joinListeningRoom,
  leaveListeningRoom,
  publishRoomPlayback,
  type ListeningRoom,
  type RoomPlayback,
} from '../services/listeningRooms'
import {
  expectedPosition,
  hasSameQueueIds,
  isRemotePlaybackEcho,
  playbackSignature,
  roomQueue,
  shouldApplyRemotePlayback,
  snapshotForPlayer,
  type RemotePlaybackEcho,
} from './roomSync'

const MEMBERSHIP_STORAGE_KEY = 'softyfy-listening-room-v1'
const MEMBER_ID_STORAGE_KEY = 'softyfy-listener-id-v1'
const ROOM_POLL_MS = 900
const SEEK_DETECTION_THRESHOLD_S = 1.8
const PLAYBACK_DRIFT_THRESHOLD_S = 3.6

interface RoomMembership {
  code: string
  memberId: string
}

interface ListeningRoomContextValue {
  room: ListeningRoom | null
  memberId: string
  connected: boolean
  busy: boolean
  error: string | null
  createRoom: () => Promise<void>
  joinRoom: (code: string) => Promise<void>
  leaveRoom: () => Promise<void>
  clearError: () => void
}

const ListeningRoomContext = createContext<ListeningRoomContextValue | null>(null)

function getMemberId(): string {
  try {
    const stored = window.localStorage.getItem(MEMBER_ID_STORAGE_KEY)
    if (stored && /^[A-Za-z0-9_-]{8,80}$/.test(stored)) return stored
    const generated = typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID()
      : `listener_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 12)}`
    window.localStorage.setItem(MEMBER_ID_STORAGE_KEY, generated)
    return generated
  } catch {
    return `listener_${Date.now().toString(36)}_${Math.random().toString(36).slice(2, 12)}`
  }
}

function readMembership(): RoomMembership | null {
  try {
    const value = JSON.parse(window.localStorage.getItem(MEMBERSHIP_STORAGE_KEY) || 'null') as RoomMembership | null
    return value && /^\d{5}$/.test(value.code) && typeof value.memberId === 'string'
      ? value
      : null
  } catch {
    return null
  }
}

export function ListeningRoomProvider({ children }: { children: ReactNode }) {
  const player = usePlayer()
  const playerRef = useRef(player)
  playerRef.current = player

  const [memberId] = useState(getMemberId)
  const [membership, setMembership] = useState<RoomMembership | null>(readMembership)
  const [room, setRoom] = useState<ListeningRoom | null>(null)
  const [connected, setConnected] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const membershipKey = membership ? `${membership.code}:${membership.memberId}` : ''
  const initializedKeyRef = useRef('')
  const skipInitialApplyRef = useRef(false)
  const lastAppliedVersionRef = useRef(0)
  const remoteEchoRef = useRef<RemotePlaybackEcho | null>(null)
  const lastSeekCorrectionAtRef = useRef(0)
  const lastLocalSignatureRef = useRef('')
  const lastLocalSampleRef = useRef({ songId: '', time: 0, at: Date.now(), playing: false })

  const saveMembership = useCallback((next: RoomMembership | null) => {
    try {
      if (next) window.localStorage.setItem(MEMBERSHIP_STORAGE_KEY, JSON.stringify(next))
      else window.localStorage.removeItem(MEMBERSHIP_STORAGE_KEY)
    } catch {
      // The current page can still use a room if browser storage is disabled.
    }
    setMembership(next)
  }, [])

  const createRoom = useCallback(async () => {
    setBusy(true)
    setError(null)
    try {
      let created = await createListeningRoom(memberId)
      const initial = snapshotForPlayer(playerRef.current)
      if (initial) {
        created = await publishRoomPlayback(created.code, memberId, initial)
        lastLocalSignatureRef.current = playbackSignature(initial)
      }
      const nextMembership = { code: created.code, memberId }
      setRoom(created)
      setConnected(true)
      lastAppliedVersionRef.current = created.playback?.version ?? 0
      remoteEchoRef.current = null
      skipInitialApplyRef.current = true
      initializedKeyRef.current = ''
      saveMembership(nextMembership)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not create the room.')
      throw cause
    } finally {
      setBusy(false)
    }
  }, [memberId, saveMembership])

  const joinRoom = useCallback(async (rawCode: string) => {
    const code = rawCode.replace(/\D/g, '').slice(0, 5)
    if (code.length !== 5) {
      const invalid = new Error('Enter the five-digit room code.')
      setError(invalid.message)
      throw invalid
    }

    setBusy(true)
    setError(null)
    try {
      if (membership && membership.code !== code) {
        await leaveListeningRoom(membership.code, membership.memberId).catch(() => undefined)
      }
      const joined = await joinListeningRoom(code, memberId)
      const nextMembership = { code: joined.code, memberId }
      initializedKeyRef.current = ''
      lastAppliedVersionRef.current = 0
      lastLocalSignatureRef.current = ''
      remoteEchoRef.current = null
      skipInitialApplyRef.current = false
      setRoom(joined)
      setConnected(false)
      saveMembership(nextMembership)
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : 'Could not join the room.')
      throw cause
    } finally {
      setBusy(false)
    }
  }, [memberId, membership, saveMembership])

  const leaveRoom = useCallback(async () => {
    if (!membership) return
    setBusy(true)
    setError(null)
    try {
      await leaveListeningRoom(membership.code, membership.memberId)
    } catch (cause) {
      // Clear local membership even if the room expired or the network dropped.
      setError(cause instanceof Error ? cause.message : 'The room connection ended.')
    } finally {
      initializedKeyRef.current = ''
      lastAppliedVersionRef.current = 0
      lastLocalSignatureRef.current = ''
      remoteEchoRef.current = null
      skipInitialApplyRef.current = false
      setRoom(null)
      setConnected(false)
      saveMembership(null)
      setBusy(false)
    }
  }, [membership, saveMembership])

  useEffect(() => {
    if (!membership || !membershipKey) {
      setRoom(null)
      setConnected(false)
      initializedKeyRef.current = ''
      remoteEchoRef.current = null
      return
    }

    let active = true
    let requestInFlight = false
    initializedKeyRef.current = ''
    setConnected(false)

    const seedLocalState = (playback: RoomPlayback | null, serverTime?: number) => {
      if (playback) {
        const position = expectedPosition(playback, serverTime)
        lastLocalSignatureRef.current = playbackSignature(playback)
        lastLocalSampleRef.current = {
          songId: playback.track.id,
          time: position,
          at: Date.now(),
          playing: playback.playing,
        }
        return
      }
      const snapshot = snapshotForPlayer(playerRef.current)
      lastLocalSignatureRef.current = playbackSignature(snapshot)
      lastLocalSampleRef.current = {
        songId: snapshot?.track.id ?? '',
        time: snapshot?.position ?? 0,
        at: Date.now(),
        playing: snapshot?.playing ?? false,
      }
    }

    const applyPlayback = (playback: RoomPlayback, serverTime?: number, initial = false) => {
      if (!shouldApplyRemotePlayback({
        playback,
        memberId: membership.memberId,
        lastAppliedVersion: lastAppliedVersionRef.current,
        initial,
      })) return

      const appliedAt = Date.now()
      const targetPosition = expectedPosition(playback, serverTime)
      lastAppliedVersionRef.current = Math.max(lastAppliedVersionRef.current, playback.version)
      remoteEchoRef.current = {
        trackId: playback.track.id,
        playing: playback.playing,
        position: targetPosition,
        appliedAt,
        version: playback.version,
      }
      seedLocalState(playback, serverTime)

      const currentPlayer = playerRef.current
      const currentSong = currentPlayer.currentSong
      const localStreams = new Map(
        currentPlayer.queue
          .filter((song) => song.audioSrc)
          .map((song) => [song.id, song]),
      )
      const sharedQueue = playback.queue.map((song) => {
        const local = localStreams.get(song.id)
        return local ? { ...song, audioSrc: local.audioSrc, audioSrcLQ: local.audioSrcLQ } : song
      })
      const targetSong = sharedQueue.find((song) => song.id === playback.track.id) ?? playback.track
      const queue = roomQueue(targetSong, sharedQueue.filter((song) => song.id !== targetSong.id))
      // playSong deliberately keeps the existing queue when the same song is
      // already selected. A joiner can therefore end up with only the current
      // track and no Next target. Force the shared queue whenever it differs.
      const forceQueue = !hasSameQueueIds(currentPlayer.queue, queue)

      if (currentSong?.id !== targetSong.id || forceQueue) {
        currentPlayer.playSong(targetSong, queue, 'sequential', {
          startAt: targetPosition,
          autoplay: playback.playing,
          forceQueue,
        })
        return
      }

      if (!currentSong.audioSrc && (currentPlayer.status === 'loading' || currentPlayer.status === 'error')) {
        currentPlayer.playSong(targetSong, queue, 'sequential', {
          startAt: targetPosition,
          autoplay: playback.playing,
        })
        return
      }

      const drift = Math.abs(currentPlayer.currentTime - targetPosition)
      const explicitSeek = drift > 5 && currentPlayer.status === 'playing'
      const stableDrift = playback.playing
        && currentPlayer.status === 'playing'
        && drift > PLAYBACK_DRIFT_THRESHOLD_S
        && appliedAt - lastSeekCorrectionAtRef.current > 7000
      const pausedDrift = !playback.playing && drift > 1.5
      if (explicitSeek || stableDrift || pausedDrift) {
        currentPlayer.seek(targetPosition)
        lastSeekCorrectionAtRef.current = appliedAt
      }

      // Use playback intent, not just status: a track that is still buffering
      // with autoplay disabled is paused from the listener's point of view.
      if (playback.playing && !currentPlayer.playbackIntent) currentPlayer.togglePlay()
      if (!playback.playing && currentPlayer.playbackIntent) currentPlayer.pause()
    }

    const refreshRoom = async () => {
      if (requestInFlight) return
      requestInFlight = true
      try {
        const latest = await fetchListeningRoom(membership.code, membership.memberId)
        if (!active) return

        setRoom((current) => {
          const currentVersion = current?.playback?.version ?? -1
          const latestVersion = latest.playback?.version ?? -1
          return current?.code === latest.code && currentVersion > latestVersion ? current : latest
        })
        setConnected(true)
        setError(null)

        if (initializedKeyRef.current !== membershipKey) {
          initializedKeyRef.current = membershipKey
          lastAppliedVersionRef.current = 0
          if (skipInitialApplyRef.current) {
            // The creator already published its current player state. Re-applying
            // it here would only restart the same track on the host device.
            skipInitialApplyRef.current = false
            lastAppliedVersionRef.current = latest.playback?.version ?? 0
          } else if (latest.playback) {
            applyPlayback(latest.playback, latest.serverTime, true)
          }
          seedLocalState(latest.playback, latest.serverTime)
        } else if (latest.playback) {
          applyPlayback(latest.playback, latest.serverTime)
        }
      } catch (cause) {
        if (!active) return
        if (cause instanceof Error && /room not found/i.test(cause.message)) {
          initializedKeyRef.current = ''
          setRoom(null)
          setConnected(false)
          setError('This room is no longer active. Create or join a room again.')
          saveMembership(null)
          return
        }
        setConnected(false)
        setError(cause instanceof Error ? cause.message : 'Reconnecting to the room…')
      } finally {
        requestInFlight = false
      }
    }

    void refreshRoom()
    const timer = window.setInterval(() => { void refreshRoom() }, ROOM_POLL_MS)
    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [membershipKey, membership])

  useEffect(() => {
    if (!membership || !room || !connected || initializedKeyRef.current !== membershipKey) return
    const current = playerRef.current
    const snapshot = snapshotForPlayer(current)
    if (!snapshot) {
      lastLocalSignatureRef.current = ''
      lastLocalSampleRef.current = { songId: '', time: 0, at: Date.now(), playing: false }
      return
    }
    // One device's stream failure must not pause the other one's working audio.
    if (current.status === 'error') return

    const now = Date.now()
    const signature = playbackSignature(snapshot)
    const previousSample = lastLocalSampleRef.current
    const elapsed = Math.max(0, now - previousSample.at) / 1000
    const expectedLocalTime = previousSample.time + (previousSample.playing ? elapsed : 0)
    const trackChanged = previousSample.songId !== snapshot.track.id
    const seeked = !trackChanged && Math.abs(snapshot.position - expectedLocalTime) > SEEK_DETECTION_THRESHOLD_S
    const changed = signature !== lastLocalSignatureRef.current

    lastLocalSignatureRef.current = signature
    lastLocalSampleRef.current = {
      songId: snapshot.track.id,
      time: snapshot.position,
      at: now,
      playing: snapshot.playing,
    }

    // A listener that just applied the other device's change must not send it
    // straight back. Host and joiner use this exact same publish path, so the
    // most recent control from either phone wins without a heartbeat fighting
    // it a few seconds later.
    if (isRemotePlaybackEcho(remoteEchoRef.current, snapshot, now)) return
    if (!changed && !seeked) return

    void publishRoomPlayback(membership.code, membership.memberId, snapshot)
      .then((updated) => {
        lastAppliedVersionRef.current = Math.max(lastAppliedVersionRef.current, updated.playback?.version ?? 0)
        setRoom((currentRoom) => {
          const currentVersion = currentRoom?.playback?.version ?? -1
          const updatedVersion = updated.playback?.version ?? -1
          return currentRoom?.code === updated.code && currentVersion > updatedVersion ? currentRoom : updated
        })
        setConnected(true)
        setError(null)
      })
      .catch((cause: unknown) => {
        lastLocalSignatureRef.current = ''
        setConnected(false)
        setError(cause instanceof Error ? cause.message : 'Could not sync playback.')
      })
  }, [membershipKey, room?.code, connected, player.currentSong?.id, player.status, player.playbackIntent, player.currentTime, player.upcomingSongs])

  const clearError = useCallback(() => setError(null), [])
  const value = useMemo<ListeningRoomContextValue>(() => ({
    room,
    memberId,
    connected,
    busy,
    error,
    createRoom,
    joinRoom,
    leaveRoom,
    clearError,
  }), [room, memberId, connected, busy, error, createRoom, joinRoom, leaveRoom, clearError])

  return <ListeningRoomContext.Provider value={value}>{children}</ListeningRoomContext.Provider>
}

export function useListeningRoom(): ListeningRoomContextValue {
  const context = useContext(ListeningRoomContext)
  if (!context) throw new Error('useListeningRoom must be used within ListeningRoomProvider')
  return context
}
