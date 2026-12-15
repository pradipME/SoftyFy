/**
 * YouTube Music API Service
 * Provides typed access to the Flask backend endpoints
 */

import type { Song } from '../types/song';
import { buildUrl, API_ENDPOINTS } from '../config/api';

// Response types matching backend
interface SearchResponse {
  songs: YTSong[];
  error?: string;
}

interface StreamResponse {
  streamUrl: string;
  format: string;
  bitrate: number | null;
  title: string;
  duration: number;
  error?: string;
}

interface SongDetailsResponse {
  videoId: string;
  title: string;
  artist: string;
  album: string;
  durationSec: number;
  thumbnail: string;
  streamUrl: string | null;
  viewCount: number;
  error?: string;
}

interface YTSong {
  videoId: string;
  title: string;
  artist: string;
  album: string;
  duration: string;
  durationSec: number;
  thumbnail: string;
  viewCount: number;
}

/**
 * Convert backend YTSong to frontend Song type
 * Adds source indicator and maps fields
 */
export function mapYTSongToSong(ytSong: YTSong): Song {
  return {
    id: `yt:${ytSong.videoId}`, // Prefix to distinguish from local songs
    title: ytSong.title,
    artist: ytSong.artist,
    album: ytSong.album || undefined,
    durationSec: ytSong.durationSec,
    audioSrc: '', // Will be populated with streamUrl when playing
    coverSrc: ytSong.thumbnail,
    library: 'YouTube Music',
    // Custom fields for YT Music tracks
    videoId: ytSong.videoId,
    source: 'youtube' as const,
  };
}

/**
 * Search YouTube Music for songs
 */
export async function searchSongs(query: string, limit = 20): Promise<Song[]> {
  const url = buildUrl(API_ENDPOINTS.search, { q: query, limit });
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Search failed' }));
    throw new Error(error.error || `Search failed: ${response.status}`);
  }
  
  const data: SearchResponse = await response.json();
  
  if (data.error) {
    throw new Error(data.error);
  }
  
  return data.songs.map(mapYTSongToSong);
}

/**
 * Get direct audio stream URL for a video ID
 */
export async function getStreamUrl(videoId: string): Promise<string> {
  const url = buildUrl(API_ENDPOINTS.getStream, { id: videoId });
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get stream' }));
    throw new Error(error.error || `Stream request failed: ${response.status}`);
  }
  
  const data: StreamResponse = await response.json();
  
  if (data.error) {
    throw new Error(data.error);
  }
  
  return data.streamUrl;
}

/**
 * Get complete song details including stream URL
 */
export async function getSongDetails(videoId: string): Promise<Song> {
  const url = buildUrl(API_ENDPOINTS.songDetails, { id: videoId });
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get song details' }));
    throw new Error(error.error || `Song details request failed: ${response.status}`);
  }
  
  const data: SongDetailsResponse = await response.json();
  
  if (data.error) {
    throw new Error(data.error);
  }
  
  return {
    id: `yt:${data.videoId}`,
    title: data.title,
    artist: data.artist,
    album: data.album || undefined,
    durationSec: data.durationSec,
    audioSrc: data.streamUrl || '',
    coverSrc: data.thumbnail,
    library: 'YouTube Music',
    videoId: data.videoId,
    source: 'youtube' as const,
  };
}

/**
 * Check if backend is healthy
 */
export async function checkHealth(): Promise<boolean> {
  try {
    const response = await fetch(buildUrl(API_ENDPOINTS.health), {
      method: 'GET',
      mode: 'cors',
    });
    return response.ok;
  } catch {
    return false;
  }
}

// =============================================================================
// PHASE 2: Extended Catalog API Functions
// =============================================================================

// Type definitions for extended responses
export interface YTArtist {
  browseId: string;
  name: string;
  description: string;
  subscribers: string;
  avatar: string;
  thumbnails: Array<{ url: string; width: number; height: number }>;
  topSongs: YTSong[];
  albums: Array<{ browseId: string; title: string; type: string; year: string; thumbnails: Array<{ url: string }> }>;
  singles: Array<{ browseId: string; title: string; year: string; thumbnails: Array<{ url: string }> }>;
  relatedArtists: Array<{ browseId: string; name: string; thumbnails: Array<{ url: string }> }>;
}

export interface YTAlbum {
  browseId: string;
  title: string;
  artists: Array<{ name: string; id: string }>;
  year: string;
  type: string;
  trackCount: number;
  duration: string;
  description: string;
  thumbnails: Array<{ url: string; width: number; height: number }>;
  coverUrl: string;
  tracks: YTSong[];
}

export interface YTPlaylist {
  browseId: string;
  title: string;
  author: string;
  description: string;
  trackCount: number;
  duration: string;
  thumbnails: Array<{ url: string; width: number; height: number }>;
  coverUrl: string;
  tracks: YTSong[];
}

export interface YTCharts {
  topSongs: Array<YTSong>;
  topArtists: Array<{ browseId: string; name: string; subscribers: string; thumbnails: Array<{ url: string }> }>;
  trending: Array<YTSong>;
  viral: Array<YTSong>;
}

export interface YTCategory {
  params: string;
  title: string;
  thumbnails: Array<{ url: string; width: number; height: number }>;
  playlists: Array<{ browseId: string; title: string; thumbnails: Array<{ url: string }> }>;
}

export interface YTCategoriesResponse {
  categories: YTCategory[];
}

export interface YTNewReleasesResponse {
  albums: Array<{ browseId: string; title: string; artists: Array<{ name: string }>; year: string; type: string; thumbnails: Array<{ url: string }> }>;
}

export interface YTRadioResponse {
  videoId: string;
  tracks: Array<YTSong>;
}

export interface YTSearchAllResponse {
  songs: Array<YTSong>;
  artists: Array<{ browseId: string; name: string; subscribers: string; thumbnails: Array<{ url: string }> }>;
  albums: Array<{ browseId: string; title: string; artists: Array<{ name: string }>; year: string; type: string; thumbnails: Array<{ url: string }> }>;
  playlists: Array<{ browseId: string; title: string; author: string; thumbnails: Array<{ url: string }> }>;
}

export function mapYTSongsToSongs(songs: YTSong[] | undefined | null): Song[] {
  return (songs ?? []).map(mapYTSongToSong);
}

/**
 * Get artist details with top songs, albums, singles, related artists
 */
export async function getArtist(browseId: string): Promise<YTArtist> {
  const url = buildUrl(`${API_ENDPOINTS.artist}/${browseId}`);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get artist' }));
    throw new Error(error.error || `Artist request failed: ${response.status}`);
  }
  
  return response.json();
}

/**
 * Get album details with all tracks
 */
export async function getAlbum(browseId: string): Promise<YTAlbum> {
  const url = buildUrl(`${API_ENDPOINTS.album}/${browseId}`);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get album' }));
    throw new Error(error.error || `Album request failed: ${response.status}`);
  }
  
  return response.json();
}

/**
 * Get playlist details with all tracks
 */
export async function getPlaylist(browseId: string): Promise<YTPlaylist> {
  const url = buildUrl(`${API_ENDPOINTS.playlist}/${browseId}`);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get playlist' }));
    throw new Error(error.error || `Playlist request failed: ${response.status}`);
  }
  
  return response.json();
}

/**
 * Get charts (top songs, top artists, trending, viral)
 */
export async function getCharts(): Promise<YTCharts> {
  const url = buildUrl(API_ENDPOINTS.charts);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get charts' }));
    throw new Error(error.error || `Charts request failed: ${response.status}`);
  }
  
  return response.json();
}

/**
 * Get mood/genre categories with playlists
 */
export async function getCategories(): Promise<YTCategory[]> {
  const url = buildUrl(API_ENDPOINTS.categories);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get categories' }));
    throw new Error(error.error || `Categories request failed: ${response.status}`);
  }
  
  const data: YTCategoriesResponse = await response.json();
  return data.categories;
}

/**
 * Get new releases
 */
export async function getNewReleases(): Promise<YTNewReleasesResponse> {
  const url = buildUrl(API_ENDPOINTS.newReleases);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get new releases' }));
    throw new Error(error.error || `New releases request failed: ${response.status}`);
  }
  
  return response.json();
}

/**
 * Get radio/watch playlist for a song
 */
export async function getRadio(videoId: string): Promise<Song[]> {
  const url = buildUrl(`${API_ENDPOINTS.radio}/${videoId}`);
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Failed to get radio' }));
    throw new Error(error.error || `Radio request failed: ${response.status}`);
  }
  
  const data: YTRadioResponse = await response.json();
  return mapYTSongsToSongs(data.tracks);
}

/**
 * Search all types: songs, artists, albums, playlists
 */
export async function searchAll(query: string, limit = 10): Promise<YTSearchAllResponse> {
  const url = buildUrl(API_ENDPOINTS.searchAll, { q: query, limit });
  
  const response = await fetch(url, {
    method: 'GET',
    headers: { 'Content-Type': 'application/json' },
    mode: 'cors',
  });
  
  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: 'Search failed' }));
    throw new Error(error.error || `Search failed: ${response.status}`);
  }
  
  return response.json();
}

// Extended types for Phase 2 (will be implemented when backend adds endpoints)
export interface YTAlbumTrack {
  videoId: string;
  title: string;
  artist: string;
  album: string;
  duration: string;
  durationSec: number;
  thumbnail: string;
  viewCount: number;
}