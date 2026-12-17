import { useCallback, useEffect, useState } from 'react'
import { SONGS_BY_ID } from '../data/songs'
import type { Song } from '../types/song'

const STORAGE_KEY = 'softyfy:likedSongs'
const SONGS_STORAGE_KEY = 'softyfy:likedSongRecords'
const EVENT_NAME = 'softyfy:liked-song-change'

function readLikedIds(): string[] {
  try {
    const value: unknown = JSON.parse(window.localStorage.getItem(STORAGE_KEY) ?? '[]')
    return Array.isArray(value) ? [...new Set(value.filter((id): id is string => typeof id === 'string'))] : []
  } catch {
    return []
  }
}

function isSong(value: unknown): value is Song {
  if (typeof value !== 'object' || value === null) return false
  const song = value as Partial<Song>
  return typeof song.id === 'string' && typeof song.title === 'string' &&
    typeof song.artist === 'string' && typeof song.durationSec === 'number' &&
    typeof song.audioSrc === 'string' && typeof song.coverSrc === 'string' &&
    typeof song.library === 'string'
}

function readLikedSongRecords(): Song[] {
  try {
    const value: unknown = JSON.parse(window.localStorage.getItem(SONGS_STORAGE_KEY) ?? '[]')
    return Array.isArray(value)
      ? value.filter(isSong).filter((song) => song.source === 'youtube').map((song) =>
          /youtube/i.test(song.library) ? { ...song, library: 'Music' } : song,
        )
      : []
  } catch {
    return []
  }
}

function readLikedSongs(): Song[] {
  const records = new Map<string, Song>()
  for (const song of readLikedSongRecords()) records.set(song.id, song)
  return readLikedIds()
    .map((id) => records.get(id) ?? SONGS_BY_ID[id])
    .filter((song): song is Song => song !== undefined)
}

/** Keeps the player heart state in sync and saves playable song details. */
export function useLikedSong(songId: string | undefined, song?: Song) {
  const [liked, setLiked] = useState(() => songId !== undefined && readLikedIds().includes(songId))

  useEffect(() => {
    setLiked(songId !== undefined && readLikedIds().includes(songId))
  }, [songId])

  useEffect(() => {
    if (!songId || !song || !readLikedIds().includes(songId)) return
    const records = readLikedSongRecords()
    if (records.some((record) => record.id === songId)) return
    try {
      window.localStorage.setItem(SONGS_STORAGE_KEY, JSON.stringify([...records, song]))
      window.dispatchEvent(new CustomEvent(EVENT_NAME, { detail: { id: songId, liked: true } }))
    } catch { /* Storage can be unavailable. */ }
  }, [songId, song])

  useEffect(() => {
    const handleChange = (event: Event) => {
      const detail = (event as CustomEvent<{ id: string; liked: boolean }>).detail
      if (detail?.id === songId) setLiked(detail.liked)
    }
    window.addEventListener(EVENT_NAME, handleChange)
    return () => window.removeEventListener(EVENT_NAME, handleChange)
  }, [songId])

  const toggleLiked = useCallback(() => {
    if (songId === undefined) return
    const ids = readLikedIds()
    const nextLiked = !ids.includes(songId)
    const nextIds = nextLiked ? [...ids, songId] : ids.filter((id) => id !== songId)
    const records = readLikedSongRecords().filter((record) => record.id !== songId)
    if (nextLiked && song) records.push(song)
    try {
      window.localStorage.setItem(STORAGE_KEY, JSON.stringify(nextIds))
      window.localStorage.setItem(SONGS_STORAGE_KEY, JSON.stringify(records))
    } catch { /* Storage can be unavailable. */ }
    setLiked(nextLiked)
    window.dispatchEvent(new CustomEvent(EVENT_NAME, { detail: { id: songId, liked: nextLiked } }))
  }, [songId, song])

  return { liked, toggleLiked }
}

/** Liked tracks in like order; syncs immediately when the player heart changes. */
export function useLikedSongs(): Song[] {
  const [songs, setSongs] = useState(readLikedSongs)

  useEffect(() => {
    const sync = () => setSongs(readLikedSongs())
    const onStorage = (event: StorageEvent) => {
      if (event.key === STORAGE_KEY || event.key === SONGS_STORAGE_KEY) sync()
    }
    window.addEventListener(EVENT_NAME, sync)
    window.addEventListener('storage', onStorage)
    return () => {
      window.removeEventListener(EVENT_NAME, sync)
      window.removeEventListener('storage', onStorage)
    }
  }, [])

  return songs
}
