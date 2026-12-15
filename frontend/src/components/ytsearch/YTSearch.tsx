import type { Song } from '../../types/song'
import { API_BASE } from '../../config/api'

/**
 * YouTube Music Integration for SoftyFy
 * Bypasses restriction by getting direct audio CDN links from our Flask backend.
 */

export interface YTResult {
  videoId: string
  title: string
  artist: string
  thumbnail: string
  duration: number
}

// Global search function to fetch from our Python backend
export async function searchYouTube(query: string): Promise<YTResult[]> {
  // We use public Invidious or our own proxy for metadata search
  // For now, let's use a public Invidious instance to get search results (metadata only)
  const response = await fetch(`https://inv.tux.pizza/api/v1/search?q=${encodeURIComponent(query)}&type=video`)
  const data = await response.json()

  return data.map((item: any) => ({
    videoId: item.videoId,
    title: item.title,
    artist: item.author,
    thumbnail: item.videoThumbnails[0]?.url,
    duration: item.lengthSeconds
  }))
}

// Fetches the actual playable URL from our backend
export async function getPlayableUrl(videoId: string): Promise<string | null> {
  try {
    const response = await fetch(`${API_BASE}/stream?id=${videoId}`)
    const data = await response.json()
    return data.url || null
  } catch (err) {
    console.error("Backend error:", err)
    return null
  }
}

// Helper to convert YTResult to App Song type
export function ytToSong(yt: YTResult, streamUrl: string): Song {
  return {
    id: `yt-${yt.videoId}`,
    title: yt.title,
    artist: yt.artist,
    durationSec: yt.duration,
    audioSrc: streamUrl,
    coverSrc: yt.thumbnail,
    library: 'YouTube Music'
  }
}
