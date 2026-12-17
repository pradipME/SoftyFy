import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getPlaylist, getStreamVariants } from '../../services/ytMusicApi'
import { usePlayer } from '../../context/PlayerContext'
import type { Song } from '../../types/song'
import { SongRow } from '../../components/song/SongRow'
import { PlayIcon, ShuffleIcon, ListMusicIcon, CalendarIcon, ClockIcon, UserIcon } from '../../components/ui/icons'

export function PlaylistPage() {
  const { browseId } = useParams<{ browseId: string }>()
  const { playSong } = usePlayer()
  const [playlist, setPlaylist] = useState<{
    browseId: string
    title: string
    author: string
    description: string
    trackCount: number
    duration: string
    thumbnails: Array<{ url: string }>
    coverUrl: string
    tracks: Array<{
      videoId: string
      title: string
      artist: string
      album: string
      duration: string
      durationSec: number
      thumbnail: string
      viewCount: number
    }>
  } | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!browseId) {
      setError('Missing playlist id')
      setLoading(false)
      return
    }
    const id = browseId

    let cancelled = false

    async function fetchPlaylist() {
      setLoading(true)
      setError(null)

      try {
        const data = await getPlaylist(id)
        if (!cancelled) {
          setPlaylist(data)
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[PlaylistPage] Fetch error:', err)
          setError('Could not load this playlist. Try again in a moment.')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    fetchPlaylist()

    return () => {
      cancelled = true
    }
  }, [browseId])

  const mapToSong = (item: any): Song => ({
    id: `yt:${item.videoId}`,
    title: item.title,
    artist: item.artist,
    album: item.album || undefined,
    durationSec: item.durationSec,
    audioSrc: '',
    coverSrc: item.thumbnail,
    library: 'Music',
    videoId: item.videoId,
    source: 'youtube',
  })

  const handlePlayAll = async (songs: Song[]) => {
    // Resolve stream URLs for songs that don't have audioSrc
    const playQueue = await Promise.all(songs.map(async (song) => {
      if (song.audioSrc || !song.videoId) return song
      try {
        const streams = await getStreamVariants(song.videoId!)
        return { ...song, audioSrc: streams.high, audioSrcLQ: streams.low }
      } catch (e) {
        console.error(`Failed to get stream for ${song.videoId}`, e)
        return song
      }
    }))
    playSong(playQueue[0], playQueue)
  }

  if (loading) {
    return (
      <div className="sonic-page">
        <div className="animate-pulse space-y-8">
          <div className="flex flex-col md:flex-row gap-8">
            <div className="w-48 h-48 md:w-64 md:h-64 bg-white/05 rounded-lg" />
            <div className="flex-1 space-y-4">
              <div className="h-8 bg-white/10 rounded w-1/3" />
              <div className="h-4 bg-white/05 rounded w-1/2" />
              <div className="h-4 bg-white/05 rounded w-1/4" />
            </div>
          </div>
          <div className="h-48 bg-white/05 rounded-lg" />
        </div>
      </div>
    )
  }

  if (error || !playlist) {
    return (
      <div className="sonic-page">
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Unable to load playlist</strong>
            <p>{error || 'Playlist not found'}</p>
          </div>
        </div>
      </div>
    )
  }

  const tracks = playlist.tracks.map(mapToSong)
  const coverUrl = playlist.coverUrl || playlist.thumbnails[2]?.url || playlist.thumbnails[1]?.url || playlist.thumbnails[0]?.url

  return (
    <div className="sonic-page">
      {/* Hero Section */}
      <header className="mb-8">
        <div className="flex flex-col md:flex-row gap-8 mb-6">
          <div className="relative w-48 h-48 md:w-64 md:h-64 flex-shrink-0">
            {coverUrl && (
              <div className="w-full h-full rounded-lg overflow-hidden border border-white/10">
                <img
                  src={coverUrl}
                  alt={playlist.title}
                  className="w-full h-full object-cover"
                />
                <div className="absolute inset-0 bg-gradient-to-br from-transparent via-black/20 to-black/40" />
                <div className="absolute bottom-4 right-4 flex items-center gap-1 text-white/80 text-xs">
                  <ListMusicIcon className="w-4 h-4" aria-hidden="true" />
                  <span>{playlist.trackCount}</span>
                </div>
              </div>
            )}
          </div>
          <div className="flex-1 md:flex-none">
            <p className="sonic-eyebrow mb-2">Playlist</p>
            <h1 className="text-3xl md:text-4xl font-bold text-fg mb-3">{playlist.title}</h1>
            <p className="text-muted mb-2 flex items-center gap-2">
              <UserIcon className="w-4 h-4" aria-hidden="true" />
              <span>By {playlist.author}</span>
            </p>
            <div className="flex flex-wrap items-center gap-4 text-sm text-muted mb-4">
              <span className="flex items-center gap-1">
                <CalendarIcon className="w-4 h-4" aria-hidden="true" />
                {playlist.trackCount} songs
              </span>
              <span className="flex items-center gap-1">
                <ClockIcon className="w-4 h-4" aria-hidden="true" />
                {playlist.duration}
              </span>
            </div>
            <div className="flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => handlePlayAll(tracks)}
                className="flex items-center gap-2 px-6 py-3 bg-accent text-accent-fg font-medium rounded-full transition-colors hover:bg-accent/90"
              >
                <PlayIcon className="w-5 h-5" aria-hidden="true" />
                <span>Play</span>
              </button>
              <button
                type="button"
                className="flex items-center gap-2 px-6 py-3 border border-white/10 bg-white/[0.025] text-fg font-medium rounded-full transition-colors hover:border-accent/40 hover:bg-white/[0.05]"
              >
                <ShuffleIcon className="w-5 h-5" aria-hidden="true" />
                <span>Shuffle</span>
              </button>
            </div>
          </div>
        </div>

        {playlist.description && (
          <div className="prose prose-invert max-w-none text-muted">
            <p>{playlist.description}</p>
          </div>
        )}
      </header>

      {/* Tracklist */}
      <section aria-labelledby="tracklist">
        <div className="sonic-section-head mb-4">
          <div className="flex items-center gap-2">
            <ListMusicIcon className="w-5 h-5 text-accent" aria-hidden="true" />
            <div>
              <p className="sonic-eyebrow">Tracklist</p>
              <h2 id="tracklist">All tracks</h2>
            </div>
          </div>
          <button
            type="button"
            onClick={() => handlePlayAll(tracks)}
            className="flex items-center gap-2 px-4 py-2 border border-white/10 bg-white/[0.025] text-sm transition-colors hover:border-accent/40 hover:bg-white/[0.05]"
          >
            <PlayIcon className="w-4 h-4" aria-hidden="true" />
            <span>Play all</span>
          </button>
        </div>
        <div className="sonic-song-list">
          <div className="sonic-track-head" aria-hidden="true">
            <span>No.</span>
            <span />
            <span>Track</span>
            <span>Album</span>
            <span>Time</span>
          </div>
          {tracks.map((song, index) => (
            <SongRow key={song.id} song={song} queue={tracks} index={index} />
          ))}
        </div>
      </section>
    </div>
  )
}
