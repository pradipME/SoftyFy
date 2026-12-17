import type { Song } from '../types/song'

// Static tracks were removed; playback now comes from live search results.
export const SONGS: Song[] = []

/** Quick lookup by id (used by the player to restore a saved queue). */
export const SONGS_BY_ID: Record<string, Song> = Object.fromEntries(
  SONGS.map((song) => [song.id, song]),
)

/** All unique library/album names, in the order they first appear. */
export const LIBRARIES = [...new Set(SONGS.map((s) => s.library))]

/** Songs grouped by library name. */
export const SONGS_BY_LIBRARY: Record<string, Song[]> = Object.fromEntries(
  LIBRARIES.map((lib) => [lib, SONGS.filter((s) => s.library === lib)]),
)
























































































