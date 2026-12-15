import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { getArtist, getStreamUrl } from '../../services/ytMusicApi'
import { usePlayer } from '../../context/PlayerContext'
import type { Song } from '../../types/song'
import { SongRow } from '../../components/song/SongRow'
import { PlayIcon, ShuffleIcon, MusicIcon, AlbumIcon } from '../../components/ui/icons'

export function ArtistPage() {
  const { browseId } = useParams<{ browseId: string }>()
  const { playSong } = usePlayer()
  const [artist, setArtist] = useState<{
    browseId: string
    name: string
    description: string
    subscribers: string
    avatar: string
    thumbnails: Array<{ url: string }>
    topSongs: Array<{
      videoId: string
      title: string
      artist: string
      album: string
      duration: string
      durationSec: number
      thumbnail: string
      viewCount: number
    }>
    albums: Array<{ browseId: string; title: string; type: string; year: string; thumbnails: Array<{ url: string }> }>
    singles: Array<{ browseId: string; title: string; year: string; thumbnails: Array<{ url: string }> }>
    relatedArtists: Array<{ browseId: string; name: string; thumbnails: Array<{ url: string }> }>
  } | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!browseId) {
      setError('Missing artist id')
      setLoading(false)
      return
    }
    const id = browseId

    let cancelled = false

    async function fetchArtist() {
      setLoading(true)
      setError(null)

      try {
        const data = await getArtist(id)
        if (!cancelled) {
          setArtist(data)
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[ArtistPage] Fetch error:', err)
          setError(err.message || 'Failed to load artist')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    fetchArtist()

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
    library: 'YouTube Music',
    videoId: item.videoId,
    source: 'youtube',
  })

  const handlePlayAll = async (songs: Song[]) => {
    // Resolve stream URLs for songs that don't have audioSrc
    const playQueue = await Promise.all(songs.map(async (song) => {
      if (song.audioSrc || !song.videoId) return song
      try {
        const streamUrl = await getStreamUrl(song.videoId!)
        return { ...song, audioSrc: streamUrl }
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
          <div className="flex gap-8">
            <div className="w-48 h-48 bg-white/05 rounded-full" />
            <div className="flex-1 space-y-4">
              <div className="h-8 bg-white/10 rounded w-1/3" />
              <div className="h-4 bg-white/05 rounded w-1/2" />
              <div className="h-4 bg-white/05 rounded w-1/4" />
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {[1, 2, 3, 4, 5, 6].map(i => <div key={i} className="h-48 bg-white/05 rounded-lg" />)}
          </div>
        </div>
      </div>
    )
  }

  if (error || !artist) {
    return (
      <div className="sonic-page">
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Unable to load artist</strong>
            <p>{error || 'Artist not found'}</p>
          </div>
        </div>
      </div>
    )
  }

  const topSongs = artist.topSongs.map(mapToSong)
  const avatarUrl = artist.avatar || artist.thumbnails[2]?.url || artist.thumbnails[1]?.url || artist.thumbnails[0]?.url

  return (
    <div className="sonic-page">
      {/* Hero Section */}
      <header className="mb-8">
        <div className="flex flex-col md:flex-row gap-8 mb-6">
          <div className="relative w-48 h-48 md:w-64 md:h-64 flex-shrink-0">
            {avatarUrl && (
              <img
                src={avatarUrl}
                alt={artist.name}
                className="w-full h-full object-cover rounded-full border border-white/10"
              />
            )}
          </div>
          <div className="flex-1 md:flex-none">
            <p className="sonic-eyebrow mb-2">Artist</p>
            <h1 className="text-3xl md:text-4xl font-bold text-fg mb-3">{artist.name}</h1>
            <p className="text-muted mb-4">{artist.subscribers} subscribers</p>
            <div className="flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => handlePlayAll(topSongs)}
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

        {artist.description && (
          <div className="prose prose-invert max-w-none text-muted">
            <p>{artist.description}</p>
          </div>
        )}
      </header>

      {/* Top Songs */}
      {topSongs.length && (
        <section className="mb-10" aria-labelledby="top-songs">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <MusicIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Top Songs</p>
                <h2 id="top-songs">Popular tracks</h2>
              </div>
            </div>
            <button
              type="button"
              onClick={() => handlePlayAll(topSongs)}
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
            {topSongs.map((song, index) => (
              <SongRow key={song.id} song={song} queue={topSongs} index={index} showSourceBadge={true} />
            ))}
          </div>
        </section>
      )}

      {/* Albums */}
      {artist.albums.length && (
        <section className="mb-10" aria-labelledby="albums">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <AlbumIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Albums</p>
                <h2 id="albums">All albums</h2>
              </div>
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {artist.albums.map((album) => {
              const thumb = album.thumbnails[2]?.url || album.thumbnails[1]?.url || album.thumbnails[0]?.url
              return (
                <a
                  key={album.browseId}
                  href={`/ytmusic/album/${album.browseId}`}
                  className="group block"
                >
                  <div className="relative aspect-square mb-3 rounded-lg overflow-hidden">
                    {thumb && (
                      <img
                        src={thumb}
                        alt=""
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                        loading="lazy"
                      />
                    )}
                  </div>
                  <h4 className="font-medium text-fg truncate mb-1">{album.title}</h4>
                  <p className="text-sm text-muted truncate">{album.year} · {album.type}</p>
                </a>
              )
            })}
          </div>
        </section>
      )}

      {/* Singles */}
      {artist.singles.length && (
        <section className="mb-10" aria-labelledby="singles">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <MusicIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Singles & EPs</p>
                <h2 id="singles">Singles and EPs</h2>
              </div>
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {artist.singles.map((single) => {
              const thumb = single.thumbnails[2]?.url || single.thumbnails[1]?.url || single.thumbnails[0]?.url
              return (
                <a
                  key={single.browseId}
                  href={`/ytmusic/album/${single.browseId}`}
                  className="group block"
                >
                  <div className="relative aspect-square mb-3 rounded-lg overflow-hidden">
                    {thumb && (
                      <img
                        src={thumb}
                        alt=""
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                        loading="lazy"
                      />
                    )}
                  </div>
                  <h4 className="font-medium text-fg truncate mb-1">{single.title}</h4>
                  <p className="text-sm text-muted truncate">{single.year} · Single</p>
                </a>
              )
            })}
          </div>
        </section>
      )}

      {/* Related Artists */}
      {artist.relatedArtists.length && (
        <section className="mb-10" aria-labelledby="related-artists">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <MusicIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Related</p>
                <h2 id="related-artists">Similar artists</h2>
              </div>
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {artist.relatedArtists.map((related) => {
              const thumb = related.thumbnails[2]?.url || related.thumbnails[1]?.url || related.thumbnails[0]?.url
              return (
                <a
                  key={related.browseId}
                  href={`/ytmusic/artist/${related.browseId}`}
                  className="group block"
                >
                  <div className="relative aspect-square mb-3 rounded-full overflow-hidden">
                    {thumb && (
                      <img
                        src={thumb}
                        alt=""
                        className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                        loading="lazy"
                      />
                    )}
                  </div>
                  <h4 className="font-medium text-fg truncate mb-1">{related.name}</h4>
                </a>
              )
            })}
          </div>
        </section>
      )}
    </div>
  )
}