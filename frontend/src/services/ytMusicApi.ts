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
  streamUrlLQ?: string;
  format: string;
  bitrate: number | null;
  bitrateLQ?: number | null;
  title: string;
  duration: number;
  error?: string;
}

export interface StreamVariants {
  high: string;
  low: string;
}

interface SongDetailsResponse {
  videoId: string;
  title: string;
  artist: string;
  album: string;
  durationSec: number;
  thumbnail: string | null;
  streamUrl: string | null;
  streamUrlLQ?: string | null;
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
    library: 'Music',
    // Custom fields for YT Music tracks
    videoId: ytSong.videoId,
    source: 'youtube' as const,
  };
}

/**
 * Search YouTube Music for songs via the Flask backend
 */
export async function searchSongs(query: string, limit = 20, signal?: AbortSignal): Promise<Song[]> {
  const url = buildUrl(API_ENDPOINTS.search, { q: query, limit });

  const response = await fetch(url, {
    method: 'GET',
    headers: {
      'ngrok-skip-browser-warning': 'true',
      'Content-Type': 'application/json',
    },
    credentials: 'omit',
    signal,
  });

  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: `HTTP ${response.status}` }));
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
export async function getStreamVariants(videoId: string): Promise<StreamVariants> {
  const url = buildUrl(API_ENDPOINTS.getStream, { id: videoId });

  const response = await fetch(url, {
    method: 'GET',
    headers: {
      'ngrok-skip-browser-warning': 'true',
      'Content-Type': 'application/json',
    },
    credentials: 'omit',
  });

  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: `HTTP ${response.status}` }));
    throw new Error(error.error || `Stream request failed: ${response.status}`);
  }

  const data: StreamResponse = await response.json();

  if (data.error) {
    throw new Error(data.error);
  }

  if (!data.streamUrl) {
    throw new Error('Backend returned an empty stream URL');
  }

  return { high: data.streamUrl, low: data.streamUrlLQ || data.streamUrl };
}

/** Backwards-compatible helper for callers that only need the best stream. */
export async function getStreamUrl(videoId: string): Promise<string> {
  return (await getStreamVariants(videoId)).high;
}

/**
 * Get complete song details including stream URL
 */
export async function getSongDetails(videoId: string): Promise<Song> {
  const url = buildUrl(API_ENDPOINTS.songDetails, { id: videoId });

  const response = await fetch(url, {
    method: 'GET',
    headers: {
      'ngrok-skip-browser-warning': 'true',
      'Content-Type': 'application/json',
    },
    credentials: 'omit',
  });

  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: `HTTP ${response.status}` }));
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
    audioSrcLQ: data.streamUrlLQ || data.streamUrl || '',
    coverSrc: data.thumbnail || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
    library: 'Music',
    videoId: data.videoId,
  };
}

/**
 * Check if backend is healthy
 */
export async function checkHealth(): Promise<boolean> {
  try {
    const url = buildUrl(API_ENDPOINTS.health);
    const response = await fetch(url, {
      method: 'GET',
      headers: {
        'ngrok-skip-browser-warning': 'true',
      },
      credentials: 'omit',
    });
    return response.ok;
  } catch {
    return false;
  }
}

// Extended YouTube Music catalog responses used by the browse pages.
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
  topSongs: YTSong[];
  topArtists: Array<{ browseId: string; name: string; subscribers: string; thumbnails: Array<{ url: string }> }>;
  trending: YTSong[];
  viral: YTSong[];
}

export interface YTCategory {
  params: string;
  title: string;
  thumbnails: Array<{ url: string; width?: number; height?: number }>;
  playlists: Array<{ browseId: string; title: string; thumbnails: Array<{ url: string }> }>;
}

export interface YTCategoriesResponse {
  categories: YTCategory[];
}

export interface YTNewReleasesResponse {
  albums: Array<{
    browseId: string;
    title: string;
    artists: Array<{ name: string }>;
    year: string;
    type: string;
    thumbnails: Array<{ url: string }>;
  }>;
}

export interface YTRadioResponse {
  videoId: string;
  tracks: YTSong[];
}

export interface YTSearchAllResponse {
  songs: YTSong[];
  artists: Array<{ browseId: string; name: string; subscribers: string; thumbnails: Array<{ url: string }> }>;
  albums: Array<{ browseId: string; title: string; artists: Array<{ name: string }>; year: string; type: string; thumbnails: Array<{ url: string }> }>;
  playlists: Array<{ browseId: string; title: string; author: string; thumbnails: Array<{ url: string }> }>;
}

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

export function mapYTSongsToSongs(songs: YTSong[] | undefined | null): Song[] {
  return (songs ?? []).map(mapYTSongToSong);
}

async function fetchCatalog<T>(endpoint: string, label: string, signal?: AbortSignal): Promise<T> {
  const response = await fetch(endpoint, {
    method: 'GET',
    headers: {
      'ngrok-skip-browser-warning': 'true',
      'Content-Type': 'application/json',
    },
    credentials: 'omit',
    signal,
  });

  if (!response.ok) {
    const error = await response.json().catch(() => ({ error: `HTTP ${response.status}` }));
    throw new Error(error.error || `${label} request failed: ${response.status}`);
  }

  return response.json() as Promise<T>;
}

export async function getArtist(browseId: string): Promise<YTArtist> {
  return fetchCatalog(buildUrl(`${API_ENDPOINTS.artist}/${encodeURIComponent(browseId)}`), 'Artist');
}

export async function getAlbum(browseId: string): Promise<YTAlbum> {
  return fetchCatalog(buildUrl(`${API_ENDPOINTS.album}/${encodeURIComponent(browseId)}`), 'Album');
}

export async function getPlaylist(browseId: string): Promise<YTPlaylist> {
  return fetchCatalog(buildUrl(`${API_ENDPOINTS.playlist}/${encodeURIComponent(browseId)}`), 'Playlist');
}

export async function getCharts(): Promise<YTCharts> {
  return fetchCatalog(buildUrl(API_ENDPOINTS.charts), 'Charts');
}

export async function getCategories(): Promise<YTCategory[]> {
  const data = await fetchCatalog<YTCategoriesResponse>(buildUrl(API_ENDPOINTS.categories), 'Categories');
  return data.categories;
}

export async function getNewReleases(): Promise<YTNewReleasesResponse> {
  return fetchCatalog(buildUrl(API_ENDPOINTS.newReleases), 'New releases');
}

export async function getRadio(videoId: string): Promise<Song[]> {
  const data = await fetchCatalog<YTRadioResponse>(
    buildUrl(`${API_ENDPOINTS.radio}/${encodeURIComponent(videoId)}`),
    'Radio',
  );
  return mapYTSongsToSongs(data.tracks);
}

const SEARCH_RESULT_CACHE = new Map<string, { expiresAt: number; value: YTSearchAllResponse }>();
const SEARCH_RESULT_TTL_MS = 5 * 60 * 1000;
const SEARCH_RESULT_MAX_ENTRIES = 64;

function searchCacheKey(query: string, limit: number): string {
  const normalized = query.toLocaleLowerCase().replace(/[^\p{L}\p{N}]/gu, '');
  return `${limit}:${normalized}`;
}

/**
 * Client-side search cache with stale-while-revalidate. A cached response is
 * returned instantly; a background refresh keeps it warm for the next query.
 */
export async function searchAll(query: string, limit = 10, signal?: AbortSignal): Promise<YTSearchAllResponse> {
  const key = searchCacheKey(query, limit);
  const cached = SEARCH_RESULT_CACHE.get(key);
  const url = buildUrl(API_ENDPOINTS.searchAll, { q: query, limit });

  const fetchFresh = () => fetchCatalog<YTSearchAllResponse>(url, 'Search', signal)
    .then((value) => {
      if (SEARCH_RESULT_CACHE.size >= SEARCH_RESULT_MAX_ENTRIES) {
        const oldest = SEARCH_RESULT_CACHE.keys().next().value as string | undefined;
        if (oldest) SEARCH_RESULT_CACHE.delete(oldest);
      }
      SEARCH_RESULT_CACHE.delete(key);
      SEARCH_RESULT_CACHE.set(key, { expiresAt: Date.now() + SEARCH_RESULT_TTL_MS, value });
      return value;
    });

  if (!cached) return fetchFresh();

  if (cached.expiresAt <= Date.now()) {
    void fetchFresh().catch(() => { /* Keep serving stale data if refresh fails. */ });
    return cached.value;
  }

  return cached.value;
}
