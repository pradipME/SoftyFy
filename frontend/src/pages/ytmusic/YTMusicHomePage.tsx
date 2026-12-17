import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getCharts, getCategories, getNewReleases, mapYTSongsToSongs, getStreamVariants } from '../../services/ytMusicApi'
import { usePlayer } from '../../context/PlayerContext'
import type { Song } from '../../types/song'
import { SongRow } from '../../components/song/SongRow'
import { PlayIcon, ChartIcon, NewReleasesIcon, CategoryIcon, ArtistIcon } from '../../components/ui/icons'

interface ChartSectionProps {
  title: string
  subtitle: string
  songs: Song[]
  onPlayAll: () => void
  icon: React.ReactNode
}

function ChartSection({ title, subtitle, songs, onPlayAll, icon }: ChartSectionProps) {
  const displaySongs = songs.slice(0, 10)
  
  return (
    <section className="mb-8" aria-labelledby={title.toLowerCase().replace(/\s+/g, '-')}>
      <div className="sonic-section-head mb-4">
        <div className="flex items-center gap-2">
          {icon}
          <div>
            <p className="sonic-eyebrow">{subtitle}</p>
            <h2 id={title.toLowerCase().replace(/\s+/g, '-')}>{title}</h2>
          </div>
        </div>
        <button
          type="button"
          onClick={onPlayAll}
          className="flex items-center gap-2 px-4 py-2 border border-white/10 bg-white/[0.025] text-sm transition-colors hover:border-accent/40 hover:bg-white/[0.05]"
        >
          <PlayIcon className="w-4 h-4" aria-hidden="true" />
          <span>Play all</span>
        </button>
      </div>
      
      <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
        {displaySongs.map((song, index) => (
          <SongRow
            key={song.id}
            song={song}
            queue={displaySongs}
            index={index}
          />
        ))}
      </div>
    </section>
  )
}

interface CategoryCardProps {
  category: {
    params: string
    title: string
    thumbnails: Array<{ url: string }>
    playlists: Array<{ browseId: string; title: string; thumbnails: Array<{ url: string }> }>
  }
}

function CategoryCard({ category }: CategoryCardProps) {
  const thumbnail = category.thumbnails[0]?.url || category.thumbnails[1]?.url || category.thumbnails[2]?.url
  
  return (
    <Link
      to={`/discover/browse/${category.params}`}
      className="group block bg-white/[0.025] border border-white/10 rounded-xl overflow-hidden transition-all hover:border-accent/40 hover:bg-white/[0.05]"
    >
      <div className="relative aspect-square">
        {thumbnail && (
          <img
            src={thumbnail}
            alt=""
            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
            loading="lazy"
          />
        )}
        <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-black/20 to-transparent" />
      </div>
      <div className="p-4">
        <h3 className="font-medium text-fg truncate">{category.title}</h3>
        <p className="text-sm text-muted mt-1">{category.playlists.length} playlists</p>
      </div>
    </Link>
  )
}

interface NewReleaseCardProps {
  album: {
    browseId: string
    title: string
    artists: Array<{ name: string }>
    year: string
    type: string
    thumbnails: Array<{ url: string }>
  }
}

function NewReleaseCard({ album }: NewReleaseCardProps) {
  const thumbnail = album.thumbnails[2]?.url || album.thumbnails[1]?.url || album.thumbnails[0]?.url
  const artistNames = album.artists.map(a => a.name).join(', ')
  
  return (
    <Link
      to={`/discover/album/${album.browseId}`}
      className="group block"
    >
      <div className="relative aspect-square mb-3">
        {thumbnail && (
          <img
            src={thumbnail}
            alt=""
            className="w-full h-full object-cover rounded-lg group-hover:scale-105 transition-transform duration-300"
            loading="lazy"
          />
        )}
      </div>
      <h4 className="font-medium text-fg truncate mb-1">{album.title}</h4>
      <p className="text-sm text-muted truncate">{artistNames}</p>
      <p className="text-xs text-muted/70">{album.year} · {album.type}</p>
    </Link>
  )
}

export function YTMusicHomePage() {
  const { playSong } = usePlayer()
  const [charts, setCharts] = useState<{
    topSongs: Song[]
    topArtists: Array<{ browseId: string; name: string; subscribers: string; thumbnails: Array<{ url: string }> }>
    trending: Song[]
    viral: Song[]
  } | null>(null)
  const [categories, setCategories] = useState<Array<{
    params: string
    title: string
    thumbnails: Array<{ url: string }>
    playlists: Array<{ browseId: string; title: string; thumbnails: Array<{ url: string }> }>
  }>>([])
  const [newReleases, setNewReleases] = useState<Array<{
    browseId: string
    title: string
    artists: Array<{ name: string }>
    year: string
    type: string
    thumbnails: Array<{ url: string }>
  }>>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false

    async function fetchData() {
      setLoading(true)
      setError(null)

      try {
        const [chartsData, categoriesData, newReleasesData] = await Promise.all([
          getCharts(),
          getCategories(),
          getNewReleases(),
        ])

        if (!cancelled) {
          setCharts({
            ...chartsData,
            topSongs: mapYTSongsToSongs(chartsData.topSongs),
            trending: mapYTSongsToSongs(chartsData.trending),
            viral: mapYTSongsToSongs(chartsData.viral),
          })
          setCategories(categoriesData)
          setNewReleases(newReleasesData.albums)
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[YTMusicHome] Fetch error:', err)
          setError('Could not load your recommendations. Try again in a moment.')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    fetchData()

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
          <p className="sonic-eyebrow">Discover</p>
          <h1 className="sonic-page-title mt-3">Discover music</h1>
        </header>
        <div className="space-y-8" aria-busy="true">
          {[1, 2, 3, 4].map(i => (
            <div key={i} className="animate-pulse">
              <div className="sonic-section-head mb-4">
                <div className="h-6 bg-white/10 rounded w-1/4" />
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
                {[1, 2, 3, 4, 5, 6].map(j => (
                  <div key={j} className="h-48 bg-white/05 rounded-lg" />
                ))}
              </div>
            </div>
          ))}
        </div>
      </div>
    )
  }

  if (error) {
    return (
      <div className="sonic-page">
        <header className="mb-8">
          <p className="sonic-eyebrow">Discover</p>
          <h1 className="sonic-page-title mt-3">Discover music</h1>
        </header>
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Unable to load</strong>
            <p>{error}</p>
            <button
              type="button"
              onClick={() => window.location.reload()}
              className="mt-4 px-4 py-2 border border-accent/50 text-accent rounded transition-colors hover:bg-accent/10"
            >
              Retry
            </button>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="sonic-page">
      <header className="mb-8">
        <p className="sonic-eyebrow">Discover</p>
        <h1 className="sonic-page-title mt-3">Discover music</h1>
        <p className="sonic-page-intro mt-2">Charts, new releases, and personalized recommendations</p>
      </header>

      {/* Top Songs */}
      {charts?.topSongs.length && (
        <ChartSection
          title="Top Songs India"
          subtitle="Trending now"
          songs={charts.topSongs}
          onPlayAll={() => handlePlayAll(charts.topSongs)}
          icon={<ChartIcon className="w-5 h-5 text-accent" aria-hidden="true" />}
        />
      )}

      {/* Trending */}
      {charts?.trending.length && (
        <ChartSection
          title="Trending"
          subtitle="Music videos on the rise"
          songs={charts.trending}
          onPlayAll={() => handlePlayAll(charts.trending)}
          icon={<ChartIcon className="w-5 h-5 text-accent" aria-hidden="true" />}
        />
      )}

      {/* Viral */}
      {charts?.viral.length && (
        <ChartSection
          title="Viral"
          subtitle="Songs blowing up"
          songs={charts.viral}
          onPlayAll={() => handlePlayAll(charts.viral)}
          icon={<ChartIcon className="w-5 h-5 text-accent" aria-hidden="true" />}
        />
      )}

      {/* Top Artists */}
      {charts?.topArtists.length && (
        <section className="mb-8" aria-labelledby="top-artists">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <ArtistIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Top Artists</p>
                <h2 id="top-artists">Trending artists</h2>
              </div>
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {charts.topArtists.slice(0, 12).map((artist) => (
              <Link
                key={artist.browseId}
                to={`/discover/artist/${artist.browseId}`}
                className="group block"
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
              </Link>
            ))}
          </div>
        </section>
      )}

      {/* Categories / Moods */}
      {categories.length && (
        <section className="mb-8" aria-labelledby="categories">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <CategoryIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Moods & Genres</p>
                <h2 id="categories">Browse by mood</h2>
              </div>
            </div>
            <Link
              to="/discover/browse"
              className="text-sm text-accent hover:underline"
            >
              View all
            </Link>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {categories.slice(0, 12).map((category) => (
              <CategoryCard key={category.params} category={category} />
            ))}
          </div>
        </section>
      )}

      {/* New Releases */}
      {newReleases.length && (
        <section className="mb-8" aria-labelledby="new-releases">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <NewReleasesIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">New Releases</p>
                <h2 id="new-releases">Latest albums & singles</h2>
              </div>
            </div>
            <Link
              to="/discover/new-releases"
              className="text-sm text-accent hover:underline"
            >
              View all
            </Link>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {newReleases.slice(0, 12).map((album) => (
              <NewReleaseCard key={album.browseId} album={album} />
            ))}
          </div>
        </section>
      )}
    </div>
  )
}
