import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getAlbum } from '../../services/ytMusicApi'
import { usePlayer } from '../../context/PlayerContext'
import type { Song } from '../../types/song'
import { SongRow } from '../../components/song/SongRow'
import { PlayIcon, ShuffleIcon, AlbumIcon, CalendarIcon, ClockIcon } from '../../components/ui/icons'

export function AlbumPage() {
  const { browseId } = useParams<{ browseId: string }>()
  const { playSong } = usePlayer()
  const [album, setAlbum] = useState<{
    browseId: string
    title: string
    artists: Array<{ name: string; id: string }>
    year: string
    type: string
    trackCount: number
    duration: string
    description: string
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
      setError('Missing album id')
      setLoading(false)
      return
    }
    const id = browseId

    let cancelled = false

    async function fetchAlbum() {
      setLoading(true)
      setError(null)

      try {
        const data = await getAlbum(id)
        if (!cancelled) {
          setAlbum(data)
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[AlbumPage] Fetch error:', err)
          setError('Could not load this album. Try again in a moment.')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    fetchAlbum()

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

  const handlePlayAll = (songs: Song[], shuffle = false) => {
    if (songs.length === 0) return

    // Keep tracks unresolved in the queue. PlayerContext resolves the selected
    // song and warms only the next one, avoiding a burst of /get-stream calls.
    const playQueue = [...songs]
    if (shuffle) {
      for (let index = playQueue.length - 1; index > 0; index -= 1) {
        const swapIndex = Math.floor(Math.random() * (index + 1))
        const current = playQueue[index]
        playQueue[index] = playQueue[swapIndex]
        playQueue[swapIndex] = current
      }
    }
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

  if (error || !album) {
    return (
      <div className="sonic-page">
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Unable to load album</strong>
            <p>{error || 'Album not found'}</p>
          </div>
        </div>
      </div>
    )
  }

  const tracks = album.tracks.map(mapToSong)
  const artistNames = album.artists.map(a => a.name).join(', ')
  const coverUrl = album.coverUrl || album.thumbnails[2]?.url || album.thumbnails[1]?.url || album.thumbnails[0]?.url

  return (
    <div className="sonic-page">
      {/* Hero Section */}
      <header className="mb-8">
        <div className="flex flex-col md:flex-row gap-8 mb-6">
          <div className="relative w-48 h-48 md:w-64 md:h-64 flex-shrink-0">
            {coverUrl && (
              <img
                src={coverUrl}
                alt={album.title}
                className="w-full h-full object-cover rounded-lg border border-white/10"
              />
            )}
          </div>
          <div className="flex-1 md:flex-none">
            <p className="sonic-eyebrow mb-2">{album.type}</p>
            <h1 className="text-3xl md:text-4xl font-bold text-fg mb-3">{album.title}</h1>
            <p className="text-muted mb-2">{artistNames}</p>
            <div className="flex flex-wrap items-center gap-4 text-sm text-muted mb-4">
              <span className="flex items-center gap-1">
                <CalendarIcon className="w-4 h-4" aria-hidden="true" />
                {album.year}
              </span>
              <span className="flex items-center gap-1">
                <ClockIcon className="w-4 h-4" aria-hidden="true" />
                {album.duration}
              </span>
              <span className="flex items-center gap-1">
                <AlbumIcon className="w-4 h-4" aria-hidden="true" />
                {album.trackCount} tracks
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
                onClick={() => handlePlayAll(tracks, true)}
                className="flex items-center gap-2 px-6 py-3 border border-white/10 bg-white/[0.025] text-fg font-medium rounded-full transition-colors hover:border-accent/40 hover:bg-white/[0.05]"
              >
                <ShuffleIcon className="w-5 h-5" aria-hidden="true" />
                <span>Shuffle</span>
              </button>
            </div>
          </div>
        </div>

        {album.description && (
          <div className="prose prose-invert max-w-none text-muted">
            <p>{album.description}</p>
          </div>
        )}
      </header>

      {/* Tracklist */}
      <section aria-labelledby="tracklist">
        <div className="sonic-section-head mb-4">
          <div className="flex items-center gap-2">
            <AlbumIcon className="w-5 h-5 text-accent" aria-hidden="true" />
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
            <span>Duration</span>
          </div>
          {tracks.map((song, index) => (
            <SongRow key={song.id} song={song} queue={tracks} index={index} />
          ))}
        </div>
      </section>
    </div>
  )
}
