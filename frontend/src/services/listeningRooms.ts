import { API_BASE } from '../config/api'
import type { Song } from '../types/song'

export interface RoomPlayback {
  track: Song
  queue: Song[]
  position: number
  playing: boolean
  updatedAt: number
  version: number
  /** Member that made this change. The backend sets it from the request. */
  actorId?: string
}

export interface ListeningRoom {
  code: string
  hostId: string
  members: string[]
  capacity: number
  playback: RoomPlayback | null
  serverTime?: number
}

async function roomRequest<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
    credentials: 'omit',
  })
  const data = await response.json().catch(() => ({})) as T & { error?: string }
  if (!response.ok) throw new Error(data.error || `Room request failed (${response.status})`)
  return data
}

export async function createListeningRoom(memberId: string): Promise<ListeningRoom> {
  const data = await roomRequest<{ room: ListeningRoom }>('/rooms', {
    method: 'POST',
    body: JSON.stringify({ memberId }),
  })
  return data.room
}

export async function joinListeningRoom(code: string, memberId: string): Promise<ListeningRoom> {
  const data = await roomRequest<{ room: ListeningRoom }>(`/rooms/${encodeURIComponent(code)}/join`, {
    method: 'POST',
    body: JSON.stringify({ memberId }),
  })
  return data.room
}

export async function fetchListeningRoom(code: string, memberId: string): Promise<ListeningRoom> {
  const query = new URLSearchParams({ memberId })
  const data = await roomRequest<{ room: ListeningRoom }>(`/rooms/${encodeURIComponent(code)}?${query}`)
  return data.room
}

export async function publishRoomPlayback(
  code: string,
  memberId: string,
  playback: Pick<RoomPlayback, 'track' | 'queue' | 'position' | 'playing'>,
): Promise<ListeningRoom> {
  const data = await roomRequest<{ room: ListeningRoom }>(`/rooms/${encodeURIComponent(code)}/playback`, {
    method: 'POST',
    body: JSON.stringify({ memberId, playback: { ...playback, actorId: memberId } }),
  })
  return data.room
}

export async function leaveListeningRoom(code: string, memberId: string): Promise<void> {
  const query = new URLSearchParams({ memberId })
  await roomRequest(`/rooms/${encodeURIComponent(code)}?${query}`, { method: 'DELETE' })
}
