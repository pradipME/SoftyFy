import type { RoomPlayback } from '../services/listeningRooms'
import type { Song } from '../types/song'

export interface RoomPlaybackSnapshot {
  track: Song
  queue: Song[]
  position: number
  playing: boolean
}

export interface RoomPlayerSnapshotSource {
  currentSong: Song | null
  upcomingSongs: Song[]
  currentTime: number
  playbackIntent: boolean
}

export interface RemotePlaybackEcho {
  trackId: string
  playing: boolean
  position: number
  appliedAt: number
  version: number
}

export const REMOTE_APPLY_GRACE_MS = 3000
export const ECHO_POSITION_TOLERANCE_S = 3

export function roomQueue(currentSong: Song, upcomingSongs: Song[]): Song[] {
  const seen = new Set<string>()
  return [currentSong, ...upcomingSongs].filter((song) => {
    if (seen.has(song.id)) return false
    seen.add(song.id)
    return true
  })
}

export function snapshotForPlayer(player: RoomPlayerSnapshotSource): RoomPlaybackSnapshot | null {
  if (!player.currentSong) return null
  return {
    track: player.currentSong,
    queue: roomQueue(player.currentSong, player.upcomingSongs),
    position: player.currentTime,
    playing: player.playbackIntent,
  }
}

export function hasSameQueueIds(
  current: readonly { id: string }[],
  target: readonly { id: string }[],
): boolean {
  return current.length === target.length
    && current.every((song, index) => song.id === target[index]?.id)
}

export function playbackSignature(
  snapshot: Pick<RoomPlaybackSnapshot, 'track' | 'queue' | 'playing'> | null,
): string {
  if (!snapshot) return ''
  return JSON.stringify([
    snapshot.track.id,
    snapshot.queue.map((song) => song.id),
    snapshot.playing,
  ])
}

export function expectedPosition(playback: RoomPlayback, serverTime?: number): number {
  const elapsed = playback.playing && typeof serverTime === 'number'
    ? Math.max(0, serverTime - playback.updatedAt) / 1000
    : 0
  const limit = playback.track.durationSec || Number.POSITIVE_INFINITY
  return Math.min(limit, playback.position + elapsed)
}

/**
 * True when a local player change is just the result of applying somebody
 * else's playback. Queue order can differ between listeners (shuffle/repeat),
 * so the echo is matched by track, intent and position only. Without this the
 * receiving device publishes the state straight back and fights the sender.
 */
export function isRemotePlaybackEcho(
  echo: RemotePlaybackEcho | null,
  snapshot: RoomPlaybackSnapshot,
  now: number,
): boolean {
  if (!echo || now - echo.appliedAt > REMOTE_APPLY_GRACE_MS) return false
  if (snapshot.track.id !== echo.trackId || snapshot.playing !== echo.playing) return false
  const expected = echo.position
    + (echo.playing ? Math.max(0, now - echo.appliedAt) / 1000 : 0)
  return Math.abs(snapshot.position - expected) <= ECHO_POSITION_TOLERANCE_S
}

export function shouldApplyRemotePlayback({
  playback,
  memberId,
  lastAppliedVersion,
  initial = false,
}: {
  playback: RoomPlayback
  memberId: string
  lastAppliedVersion: number
  initial?: boolean
}): boolean {
  if (playback.version <= lastAppliedVersion) return false
  // The device that made the change already has it locally. Applying its own
  // publish back would restart loading or pause at a stale position. On the
  // first sync (including a page reload) it must still adopt the stored state.
  if (!initial && playback.actorId === memberId) return false
  return true
}
