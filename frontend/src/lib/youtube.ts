/**
 * YouTube Music bypass using public Invidious/Piped instances.
 * Direct audio streams for ANY public YouTube/YouTube Music video.
 * No API key, no OAuth — works like a bypass.
 */

export interface YouTubeVideo {
  videoId: string
  title: string
  author: string
  authorId: string
  authorUrl: string
  viewCount: number
  lengthSeconds: number
  videoThumbnails: Array<{ quality: string; url: string; width: number; height: number }>
  description: string
  isLive: boolean
  paid: boolean
  premium: boolean
  isFamilyFriendly: boolean
  allowedRegions?: string[]
  genre?: string
  genreUrl?: string
}

/** Invidious search response format */
interface InvidiousSearchResponse {
  items: Array<{
    type: 'video' | 'channel' | 'playlist'
    videoId?: string
    title: string
    author: string
    authorId?: string
    authorUrl?: string
    viewCount?: number
    lengthSeconds?: number
    videoThumbnails?: Array<{ quality: string; url: string; width: number; height: number }>
    description?: string
    descriptionHtml?: string
    liveNow?: boolean
    paid?: boolean
    premium?: boolean
    isFamilyFriendly?: boolean
    allowedRegions?: string[]
    genre?: string
    genreUrl?: string
  }>
  continuation?: string
}

type InvidiousVideoItem = NonNullable<InvidiousSearchResponse['items'][number]> & { type: 'video'; videoId: string }

/** Public Invidious instances (rotate if one fails/blocks) */
const INVIDIOUS_INSTANCES = [
  'https://yewtu.be',
  'https://inv.nadeko.net',
  'https://inv.riverside.rocks',
  'https://inv.vern.cc',
  'https://y.artemislena.eu',
  'https://inv.tux.pizza',
  'https://invidious.snopyta.org',
  'https://invidious.nerdvpn.de',
  'https://invidious.projectsegfau.lt',
]

/** Public Piped instances (alternative frontend, sometimes more reliable) */
const PIPED_INSTANCES = [
  'https://pipedapi.kavin.rocks',
  'https://piped-api.garudalinux.org',
  'https://pipedapi.adminforge.de',
  'https://piped-api.lunar.icu',
  'https://pipedapi.tiltmag.net',
]

let currentInstanceIndex = 0
let currentBackend: 'invidious' | 'piped' = 'invidious'

function getBaseUrl(): string {
  return currentBackend === 'invidious'
    ? INVIDIOUS_INSTANCES[currentInstanceIndex]
    : PIPED_INSTANCES[currentInstanceIndex]
}

function rotateInstance(): void {
  if (currentBackend === 'invidious') {
    currentInstanceIndex = (currentInstanceIndex + 1) % INVIDIOUS_INSTANCES.length
    if (currentInstanceIndex === 0) {
      currentBackend = 'piped'
      currentInstanceIndex = 0
    }
  } else {
    currentInstanceIndex = (currentInstanceIndex + 1) % PIPED_INSTANCES.length
    if (currentInstanceIndex === 0) {
      currentBackend = 'invidious'
      currentInstanceIndex = 0
    }
  }
}

/**
 * Search YouTube/YouTube Music via Invidious/Piped.
 * Returns normalized YouTubeVideo[] — works for ALL public content.
 */
export async function searchYouTube(query: string, maxResults = 20): Promise<YouTubeVideo[]> {
  const trimmed = query.trim()
  if (!trimmed) return []

  const attempts = INVIDIOUS_INSTANCES.length + PIPED_INSTANCES.length
  for (let attempt = 0; attempt < attempts; attempt++) {
    const baseUrl = getBaseUrl()
    try {
      const url = `${baseUrl}/api/v1/search?q=${encodeURIComponent(trimmed)}&filter=video`
      const response = await fetch(url, {
        headers: { 'Accept': 'application/json' },
        signal: AbortSignal.timeout(10000),
      })
      if (!response.ok) throw new Error(`HTTP ${response.status}`)

      const data: InvidiousSearchResponse = await response.json()
      const items = data.items || []

      return items
        .filter((item): item is InvidiousVideoItem => item.type === 'video' && !!item.videoId)
        .slice(0, maxResults)
        .map((item) => ({
          videoId: item.videoId,
          title: item.title,
          author: item.author,
          authorId: item.authorId ?? '',
          authorUrl: item.authorUrl ?? '',
          viewCount: item.viewCount ?? 0,
          lengthSeconds: item.lengthSeconds ?? 0,
          videoThumbnails: item.videoThumbnails ?? [],
          description: item.description ?? '',
          isLive: item.liveNow ?? false,
          paid: item.paid ?? false,
          premium: item.premium ?? false,
          isFamilyFriendly: item.isFamilyFriendly ?? true,
          allowedRegions: item.allowedRegions,
          genre: item.genre,
          genreUrl: item.genreUrl,
        }))
    } catch (error) {
      console.warn(`[YT Bypass] ${baseUrl} failed:`, error)
      rotateInstance()
    }
  }
  throw new Error('All bypass instances failed. Try again later.')
}

/**
 * Get DIRECT AUDIO STREAM URL for a YouTube video.
 * This is the "bypass" — returns playable m4a/webm URL that works in <audio>.
 */
export async function getYouTubeAudioUrl(videoId: string): Promise<string> {
  const attempts = INVIDIOUS_INSTANCES.length + PIPED_INSTANCES.length
  for (let attempt = 0; attempt < attempts; attempt++) {
    const baseUrl = getBaseUrl()
    try {
      const endpoint = currentBackend === 'invidious'
        ? `${baseUrl}/api/v1/streams/${videoId}`
        : `${baseUrl}/streams/${videoId}`

      const response = await fetch(endpoint, {
        headers: { 'Accept': 'application/json' },
        signal: AbortSignal.timeout(10000),
      })
      if (!response.ok) throw new Error(`HTTP ${response.status}`)

      const data = await response.json()

      // Invidious: adaptiveFormats | Piped: audioStreams
      const formats = data.adaptiveFormats || data.audioStreams || []
      const audioFormat = formats
        .filter((f: any) => f.mimeType?.startsWith('audio/'))
        .sort((a: any, b: any) => (b.bitrate || 0) - (a.bitrate || 0))[0]

      if (audioFormat?.url) return audioFormat.url
      throw new Error('No audio stream found')
    } catch (error) {
      console.warn(`[YT Bypass] Stream fetch failed on ${baseUrl}:`, error)
      rotateInstance()
    }
  }
  throw new Error('Could not fetch audio stream from any bypass instance.')
}

/**
 * Convert YouTubeVideo to your app's Song type (from types/song.ts)
 */
export function youtubeToSong(video: YouTubeVideo, audioUrl: string): import('../types/song').Song {
  const thumbnail = video.videoThumbnails?.[0]?.url
    || `https://i.ytimg.com/vi/${video.videoId}/hqdefault.jpg`

  return {
    id: `yt-${video.videoId}`,
    title: video.title,
    artist: video.author,
    album: video.genre,
    durationSec: video.lengthSeconds || 0,
    audioSrc: audioUrl,
    audioSrcLQ: audioUrl, // Could fetch lower bitrate variant if needed
    coverSrc: thumbnail,
    library: 'YouTube Music',
  }
}

/**
 * Search YouTube AND fetch audio URLs in one call (for immediate playback).
 * Returns Songs ready to play through your existing player.
 */
export async function searchYouTubePlayable(query: string, maxResults = 10): Promise<import('../types/song').Song[]> {
  const videos = await searchYouTube(query, maxResults)
  const songs: import('../types/song').Song[] = []

  for (const video of videos) {
    try {
      const audioUrl = await getYouTubeAudioUrl(video.videoId)
      songs.push(youtubeToSong(video, audioUrl))
    } catch (error) {
      console.warn(`[YT Bypass] Failed to get stream for ${video.videoId}:`, error)
      // Skip videos we can't play
    }
  }
  return songs
}