import { describe, expect, it } from 'vitest'
import {
  ECHO_POSITION_TOLERANCE_S,
  hasSameQueueIds,
  isRemotePlaybackEcho,
  shouldApplyRemotePlayback,
  type RemotePlaybackEcho,
  type RoomPlaybackSnapshot,
} from './roomSync'
import type { RoomPlayback } from '../services/listeningRooms'
import type { Song } from '../types/song'

function song(id: string): Song {
  return {
    id,
    title: id,
    artist: 'Artist',
    album: 'Album',
    durationSec: 180,
    audioSrc: '',
    coverSrc: '',
    library: 'Music',
    source: 'youtube',
    videoId: 'abcdefghijk',
  }
}

function snapshot(id: string, position: number, playing: boolean): RoomPlaybackSnapshot {
  return { track: song(id), queue: [song(id)], position, playing }
}

function playback(actorId: string, version: number): RoomPlayback {
  return {
    track: song('a'),
    queue: [song('a')],
    position: 12,
    playing: true,
    updatedAt: 1_000,
    version,
    actorId,
  }
}

describe('isRemotePlaybackEcho', () => {
  const echo: RemotePlaybackEcho = {
    trackId: 'a',
    playing: true,
    position: 10,
    appliedAt: 1_000,
    version: 7,
  }

  it('matches a local follow-up at the expected position', () => {
    expect(isRemotePlaybackEcho(echo, snapshot('a', 11, true), 1_500)).toBe(true)
  })

  it('ignores queue differences between listeners', () => {
    const withOtherQueue = snapshot('a', 10, true)
    withOtherQueue.queue = [song('a'), song('b')]
    expect(isRemotePlaybackEcho(echo, withOtherQueue, 1_200)).toBe(true)
  })

  it('does not match a different track or play intent', () => {
    expect(isRemotePlaybackEcho(echo, snapshot('b', 10, true), 1_200)).toBe(false)
    expect(isRemotePlaybackEcho(echo, snapshot('a', 10, false), 1_200)).toBe(false)
  })

  it('stops matching after the grace window', () => {
    expect(isRemotePlaybackEcho(echo, snapshot('a', 10, true), 6_000)).toBe(false)
  })

  it('allows positional drift within tolerance', () => {
    const now = 1_000 + ECHO_POSITION_TOLERANCE_S * 1000
    expect(isRemotePlaybackEcho(echo, snapshot('a', 10 + ECHO_POSITION_TOLERANCE_S - 1, true), now)).toBe(true)
  })
})

describe('shouldApplyRemotePlayback', () => {
  it('applies a newer change from the other listener', () => {
    expect(shouldApplyRemotePlayback({
      playback: playback('host', 4),
      memberId: 'joiner',
      lastAppliedVersion: 3,
    })).toBe(true)
  })

  it('does not apply the change this device just published', () => {
    expect(shouldApplyRemotePlayback({
      playback: playback('joiner', 4),
      memberId: 'joiner',
      lastAppliedVersion: 3,
    })).toBe(false)
  })

  it('adopts stored state on the first sync even if this device authored it', () => {
    expect(shouldApplyRemotePlayback({
      playback: playback('joiner', 4),
      memberId: 'joiner',
      lastAppliedVersion: 0,
      initial: true,
    })).toBe(true)
  })

  it('skips old versions', () => {
    expect(shouldApplyRemotePlayback({
      playback: playback('host', 3),
      memberId: 'joiner',
      lastAppliedVersion: 4,
    })).toBe(false)
  })
})

describe('hasSameQueueIds', () => {
  it('detects a shared queue that gives the joiner a next song', () => {
    expect(hasSameQueueIds([song('a'), song('b')], [song('a'), song('b')])).toBe(true)
  })

  it('detects a one-song local queue that cannot advance', () => {
    expect(hasSameQueueIds([song('a')], [song('a'), song('b')])).toBe(false)
  })

  it('detects a different queue order', () => {
    expect(hasSameQueueIds([song('b'), song('a')], [song('a'), song('b')])).toBe(false)
  })
})
