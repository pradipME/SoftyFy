import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { getAlbum, getArtist } from '../../services/ytMusicApi'
import { usePlayer } from '../../context/PlayerContext'
import type { Song } from '../../types/song'
import { SongRow } from '../../components/song/SongRow'
import { ArrowLeftIcon, PlayIcon, MusicIcon, AlbumIcon } from '../../components/ui/icons'

type ArtistProfile = {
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
}

// Keep profiles available when the user opens an album and navigates back.
const artistProfileCache = new Map<string, ArtistProfile>()
const artistAlbumTracksCache = new Map<string, Song[]>()

export function ArtistPage() {
  const { browseId } = useParams<{ browseId: string }>()
  const navigate = useNavigate()
  const { playSong } = usePlayer()
  const [artist, setArtist] = useState<ArtistProfile | null>(() => browseId ? artistProfileCache.get(browseId) ?? null : null)
  const [loading, setLoading] = useState(() => !browseId || !artistProfileCache.has(browseId))
  const [error, setError] = useState<string | null>(null)
  const [buildingQueue, setBuildingQueue] = useState(false)

  useEffect(() => {
    if (!browseId) {
      setError('Missing artist id')
      setLoading(false)
      return
    }
    const id = browseId
    const cachedArtist = artistProfileCache.get(id)
    if (cachedArtist) {
      setArtist(cachedArtist)
      setLoading(false)
      setError(null)
      return
    }

    let cancelled = false

    async function fetchArtist() {
      setLoading(true)
      setError(null)
      setArtist(null)

      try {
        const data = await getArtist(id)
        artistProfileCache.set(id, data)
        if (!cancelled) {
          setArtist(data)
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[ArtistPage] Fetch error:', err)
          setError('Could not load this artist. Try again in a moment.')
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
    library: 'Music',
    videoId: item.videoId,
    source: 'youtube',
  })

  const handlePlayAll = async (songs: Song[]) => {
    const firstSong = songs[0]
    if (!firstSong || !artist || buildingQueue) return

    setBuildingQueue(true)
    try {
      const albums = [...new Map(
        artist.albums
          .filter((album) => album.browseId)
          .map((album) => [album.browseId, album]),
      ).values()]
      const albumTracks: Song[] = []

      // Fetch a few albums at a time to keep the profile's play action light.
      for (let start = 0; start < albums.length; start += 4) {
        const batch = albums.slice(start, start + 4)
        const tracksByAlbum = await Promise.all(batch.map(async (album) => {
          const cachedTracks = artistAlbumTracksCache.get(album.browseId)
          if (cachedTracks) return cachedTracks

          try {
            const data = await getAlbum(album.browseId)
            const tracks = data.tracks.map(mapToSong)
            artistAlbumTracksCache.set(album.browseId, tracks)
            return tracks
          } catch (albumError) {
            console.warn(`[ArtistPage] Could not load album ${album.browseId}`, albumError)
            return []
          }
        }))
        albumTracks.push(...tracksByAlbum.flat())
      }

      const seenVideoIds = new Set(songs.map((song) => song.videoId).filter(Boolean))
      const uniqueAlbumTracks = albumTracks.filter((song) => {
        const videoId = song.videoId
        if (!videoId || seenVideoIds.has(videoId)) return false
        seenVideoIds.add(videoId)
        return true
      })
      playSong(firstSong, [...songs, ...uniqueAlbumTracks])
    } finally {
      setBuildingQueue(false)
    }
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

  const topSongs = artist.topSongs.slice(0, 5).map(mapToSong)
  const topAlbums = artist.albums.slice(0, 5)
  const avatarUrl = artist.avatar || artist.thumbnails[2]?.url || artist.thumbnails[1]?.url || artist.thumbnails[0]?.url

  return (
    <div className="sonic-page sf-artist-page">
      <div className="sf-artist-toolbar">
        <button type="button" onClick={() => {
          const historyState = window.history.state as { idx?: number } | null
          if (typeof historyState?.idx === 'number' && historyState.idx > 0) navigate(-1)
          else navigate('/discover')
        }} aria-label="Back to search"><ArrowLeftIcon /></button>
        <span>ARTIST PROFILE</span>
      </div>
      {/* Hero Section */}
      <header className="sf-artist-hero mb-8">
        <div className="sf-artist-hero-body flex flex-col md:flex-row gap-8 mb-6">
          <div className="sf-artist-avatar-wrap relative w-48 h-48 md:w-64 md:h-64 flex-shrink-0">
            {avatarUrl && (
              <img
                src={avatarUrl}
                alt={artist.name}
                className="sf-artist-avatar w-full h-full object-cover rounded-full border border-white/10"
              />
            )}
          </div>
          <div className="sf-artist-copy flex-1 md:flex-none">
            <p className="sonic-eyebrow mb-2">Artist</p>
            <h1 className="sf-artist-name text-3xl md:text-4xl font-bold text-fg mb-3">{artist.name}</h1>
            {artist.subscribers && <p className="sf-artist-subscribers text-muted mb-4">{artist.subscribers} subscribers</p>}
            <div className="sf-artist-controls flex flex-wrap gap-3">
              <button
                type="button"
                onClick={() => void handlePlayAll(topSongs)}
                disabled={buildingQueue}
                className="sf-artist-play flex items-center gap-2 px-6 py-3 bg-accent text-accent-fg font-medium rounded-full transition-colors hover:bg-accent/90"
              >
                <PlayIcon className="w-5 h-5" aria-hidden="true" />
                <span>{buildingQueue ? 'Preparing queue…' : 'Play all tracks'}</span>
              </button>
            </div>
          </div>
        </div>

        {artist.description && (
          <div className="sf-artist-description prose prose-invert max-w-none text-muted">
            <p>{artist.description}</p>
          </div>
        )}
      </header>

      {/* Top Songs */}
      {topSongs.length > 0 && (
        <section className="sf-artist-section sf-artist-song-section mb-10" aria-labelledby="top-songs">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <MusicIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Top Songs</p>
                <h2 id="top-songs">Top 5 songs</h2>
              </div>
            </div>
            <button
              type="button"
              onClick={() => void handlePlayAll(topSongs)}
              disabled={buildingQueue}
              className="flex items-center gap-2 px-4 py-2 border border-white/10 bg-white/[0.025] text-sm transition-colors hover:border-accent/40 hover:bg-white/[0.05]"
            >
              <PlayIcon className="w-4 h-4" aria-hidden="true" />
              <span>{buildingQueue ? 'Preparing…' : 'Play all'}</span>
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
              <SongRow key={song.id} song={song} queue={topSongs} index={index} mode="recommendations" />
            ))}
          </div>
        </section>
      )}

      {/* Albums */}
      {topAlbums.length > 0 && (
        <section className="sf-artist-section mb-10" aria-labelledby="albums">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <AlbumIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Albums</p>
                <h2 id="albums">Popular albums</h2>
              </div>
            </div>
          </div>
          <div className="sf-artist-album-grid grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {topAlbums.map((album) => {
              const thumb = album.thumbnails[2]?.url || album.thumbnails[1]?.url || album.thumbnails[0]?.url
              return (
                <Link
                  key={album.browseId}
                  to={`/discover/album/${album.browseId}`}
                  className="sf-artist-album group block"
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
                </Link>
              )
            })}
          </div>
        </section>
      )}

      {/* Singles */}
      {artist.singles.length > 0 && (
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
                <Link
                  key={single.browseId}
                  to={`/discover/album/${single.browseId}`}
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
                </Link>
              )
            })}
          </div>
        </section>
      )}

      {/* Related Artists */}
      {artist.relatedArtists.length > 0 && (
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
                <Link
                  key={related.browseId}
                  to={`/discover/artist/${related.browseId}`}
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
                </Link>
              )
            })}
          </div>
        </section>
      )}
    </div>
  )
}
