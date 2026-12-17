import { useEffect, useState } from 'react'
import { getCharts, getStreamVariants, mapYTSongsToSongs } from '../../services/ytMusicApi'
import { usePlayer } from '../../context/PlayerContext'
import type { Song } from '../../types/song'
import { SongRow } from '../../components/song/SongRow'
import { PlayIcon, ChartIcon, TrendingUpIcon, FireIcon } from '../../components/ui/icons'

export function ChartsPage() {
  const { playSong } = usePlayer()
  const [charts, setCharts] = useState<{
    topSongs: Song[]
    topArtists: Array<{ browseId: string; name: string; subscribers: string; thumbnails: Array<{ url: string }> }>
    trending: Song[]
    viral: Song[]
  } | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false

    async function fetchCharts() {
      setLoading(true)
      setError(null)

      try {
        const data = await getCharts()
        if (!cancelled) {
          setCharts({
            topSongs: mapYTSongsToSongs(data.topSongs),
            topArtists: data.topArtists,
            trending: mapYTSongsToSongs(data.trending),
            viral: mapYTSongsToSongs(data.viral),
          })
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[ChartsPage] Fetch error:', err)
          setError('Could not load charts. Try again in a moment.')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    fetchCharts()

    return () => {
      cancelled = true
    }
  }, [])

  const handlePlayAll = async (songs: Song[]) => {
    // Resolve stream URLs for songs that don't have audioSrc
    const playQueue = await Promise.all(songs.map(async (song) => {
      if (song.audioSrc || !song.videoId) return song
      try {
        const streams = await getStreamVariants(song.videoId)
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
        <header className="mb-8">
          <p className="sonic-eyebrow">Explore</p>
          <h1 className="sonic-page-title mt-3">Charts</h1>
        </header>
        <div className="animate-pulse space-y-8">
          {[1, 2, 3, 4].map(i => (
            <div key={i}>
              <div className="sonic-section-head mb-4">
                <div className="h-6 bg-white/10 rounded w-1/4" />
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
                {[1, 2, 3, 4, 5, 6].map(j => <div key={j} className="h-48 bg-white/05 rounded-lg" />)}
              </div>
            </div>
          ))}
        </div>
      </div>
    )
  }

  if (error || !charts) {
    return (
      <div className="sonic-page">
        <header className="mb-8">
          <p className="sonic-eyebrow">Explore</p>
          <h1 className="sonic-page-title mt-3">Charts</h1>
        </header>
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Unable to load charts</strong>
            <p>{error ? 'Could not load charts. Try again in a moment.' : 'Charts not available'}</p>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="sonic-page">
      <header className="mb-8">
        <p className="sonic-eyebrow">Explore</p>
        <h1 className="sonic-page-title mt-3">Charts</h1>
        <p className="sonic-page-intro mt-2">Top songs, artists, and trending music in India</p>
      </header>

      {/* Top Songs */}
      {charts.topSongs.length && (
        <section aria-labelledby="top-songs" className="mb-8">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <ChartIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Top Songs</p>
                <h2 id="top-songs">Popular tracks</h2>
              </div>
            </div>
            <button
              type="button"
              onClick={() => handlePlayAll(charts.topSongs)}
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
              <span>Artist</span>
              <span>Time</span>
            </div>
            {charts.topSongs.map((song, index) => (
              <SongRow key={song.id} song={song} queue={charts.topSongs} index={index} />
            ))}
          </div>
        </section>
      )}

      {/* Trending */}
      {charts.trending.length && (
        <section aria-labelledby="trending" className="mb-8">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <TrendingUpIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Trending</p>
                <h2 id="trending">Trending videos</h2>
              </div>
            </div>
            <button
              type="button"
              onClick={() => handlePlayAll(charts.trending)}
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
              <span>Artist</span>
              <span>Time</span>
            </div>
            {charts.trending.map((song, index) => (
              <SongRow key={song.id} song={song} queue={charts.trending} index={index} />
            ))}
          </div>
        </section>
      )}

      {/* Viral */}
      {charts.viral.length && (
        <section aria-labelledby="viral" className="mb-8">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <FireIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Viral</p>
                <h2 id="viral">Viral songs</h2>
              </div>
            </div>
            <button
              type="button"
              onClick={() => handlePlayAll(charts.viral)}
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
              <span>Artist</span>
              <span>Time</span>
            </div>
            {charts.viral.map((song, index) => (
              <SongRow key={song.id} song={song} queue={charts.viral} index={index} />
            ))}
          </div>
        </section>
      )}

      {/* Top Artists */}
      {charts.topArtists.length && (
        <section aria-labelledby="top-artists" className="mb-8">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <ChartIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Top Artists</p>
                <h2 id="top-artists">Most popular artists</h2>
              </div>
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {charts.topArtists.map((artist) => (
              <div
                key={artist.browseId}
                className="group block cursor-pointer"
                onClick={() => window.location.href = `/discover/artist/${artist.browseId}`}
              >
                <div className="relative aspect-square mb-3 rounded-full overflow-hidden">
                  {artist.thumbnails[0]?.url && (
                    <img
                      src={artist.thumbnails[0].url}
                      alt=""
                      className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                      loading="lazy"
                    />
                  )}
                </div>
                <h4 className="font-medium text-fg truncate mb-1">{artist.name}</h4>
                <p className="text-sm text-muted truncate">{artist.subscribers} subscribers</p>
              </div>
            ))}
          </div>
        </section>
      )}
    </div>
  )
}
