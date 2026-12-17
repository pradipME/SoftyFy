import { useEffect, useState } from 'react'
import { useParams, Link } from 'react-router-dom'
import { getCategories } from '../../services/ytMusicApi'
import { CategoryIcon, PlayIcon, MusicIcon } from '../../components/ui/icons'

export function BrowsePage() {
  const { params } = useParams<{ params?: string }>()
  const [categories, setCategories] = useState<Array<{
    params: string
    title: string
    thumbnails: Array<{ url: string }>
    playlists: Array<{ browseId: string; title: string; thumbnails: Array<{ url: string }> }>
  }>>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let cancelled = false

    async function fetchCategories() {
      setLoading(true)
      setError(null)

      try {
        const data = await getCategories()
        if (!cancelled) {
          setCategories(data)
        }
      } catch (err: any) {
        if (!cancelled) {
          console.error('[BrowsePage] Fetch error:', err)
          setError('Could not load categories. Try again in a moment.')
        }
      } finally {
        if (!cancelled) {
          setLoading(false)
        }
      }
    }

    fetchCategories()

    return () => {
      cancelled = true
    }
  }, [])

  // If params is provided, show playlists for that category
  if (params) {
    const category = categories.find(c => c.params === params)
    
    if (loading && !category) {
      return (
        <div className="sonic-page">
          <header className="mb-8">
            <p className="sonic-eyebrow">Explore</p>
            <h1 className="sonic-page-title mt-3">Browse</h1>
          </header>
          <div className="animate-pulse">
            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
              {[1, 2, 3, 4, 5, 6].map(i => <div key={i} className="h-48 bg-white/05 rounded-lg" />)}
            </div>
          </div>
        </div>
      )
    }

    if (!category) {
      return (
        <div className="sonic-page">
          <header className="mb-8">
            <p className="sonic-eyebrow">Explore</p>
            <h1 className="sonic-page-title mt-3">Category not found</h1>
          </header>
          <div className="sonic-empty" role="alert">
            <div>
              <strong>Category not found</strong>
              <p>This category doesn't exist or has no playlists.</p>
            </div>
          </div>
        </div>
      )
    }

    return (
      <div className="sonic-page">
        <header className="mb-8">
          <Link
            to="/discover/browse"
            className="inline-flex items-center gap-2 text-sm text-muted hover:text-fg mb-4"
          >
            <span>←</span>
            <span>Back to categories</span>
          </Link>
          <div className="flex flex-col md:flex-row gap-8 mb-6">
            <div className="relative w-48 h-48 md:w-64 md:h-64 flex-shrink-0">
              {category.thumbnails[0]?.url && (
                <img
                  src={category.thumbnails[0].url}
                  alt={category.title}
                  className="w-full h-full object-cover rounded-lg border border-white/10"
                />
              )}
            </div>
            <div className="flex-1 md:flex-none">
              <p className="sonic-eyebrow mb-2">Mood & Genre</p>
              <h1 className="text-3xl md:text-4xl font-bold text-fg mb-3">{category.title}</h1>
              <p className="text-muted mb-4">{category.playlists.length} playlists</p>
            </div>
          </div>
        </header>

        <section aria-labelledby="playlists">
          <div className="sonic-section-head mb-4">
            <div className="flex items-center gap-2">
              <MusicIcon className="w-5 h-5 text-accent" aria-hidden="true" />
              <div>
                <p className="sonic-eyebrow">Playlists</p>
                <h2 id="playlists">Curated playlists for {category.title}</h2>
              </div>
            </div>
          </div>
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {category.playlists.map((playlist) => {
              const thumb = playlist.thumbnails[2]?.url || playlist.thumbnails[1]?.url || playlist.thumbnails[0]?.url
              return (
                <Link
                  key={playlist.browseId}
                  to={`/discover/playlist/${playlist.browseId}`}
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
                    <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-black/20 to-transparent flex items-end p-4">
                      <button
                        type="button"
                        className="w-10 h-10 rounded-full bg-accent text-accent-fg flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity"
                        aria-label={`Play ${playlist.title}`}
                      >
                        <PlayIcon className="w-5 h-5 ml-1" aria-hidden="true" />
                      </button>
                    </div>
                  </div>
                  <h4 className="font-medium text-fg truncate mb-1">{playlist.title}</h4>
                </Link>
              )
            })}
          </div>
        </section>
      </div>
    )
  }

  // Show all categories
  if (loading) {
    return (
      <div className="sonic-page">
        <header className="mb-8">
          <p className="sonic-eyebrow">Explore</p>
          <h1 className="sonic-page-title mt-3">Browse</h1>
          <p className="sonic-page-intro mt-2">Explore by mood and genre</p>
        </header>
        <div className="animate-pulse">
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
            {[1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12].map(i => <div key={i} className="h-48 bg-white/05 rounded-lg" />)}
          </div>
        </div>
      </div>
    )
  }

  if (error) {
    return (
      <div className="sonic-page">
        <header className="mb-8">
          <p className="sonic-eyebrow">Explore</p>
          <h1 className="sonic-page-title mt-3">Browse</h1>
        </header>
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Unable to load categories</strong>
            <p>Could not load categories. Try again in a moment.</p>
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="sonic-page">
      <header className="mb-8">
        <p className="sonic-eyebrow">Explore</p>
        <h1 className="sonic-page-title mt-3">Browse</h1>
        <p className="sonic-page-intro mt-2">Explore by mood and genre</p>
      </header>

      <section aria-labelledby="categories">
        <div className="sonic-section-head mb-4">
          <div className="flex items-center gap-2">
            <CategoryIcon className="w-5 h-5 text-accent" aria-hidden="true" />
            <div>
              <p className="sonic-eyebrow">Moods & Genres</p>
              <h2 id="categories">All categories</h2>
            </div>
          </div>
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
          {categories.map((category) => {
            const thumb = category.thumbnails[0]?.url || category.thumbnails[1]?.url || category.thumbnails[2]?.url
            return (
              <Link
                key={category.params}
                to={`/discover/browse/${category.params}`}
                className="group block bg-white/[0.025] border border-white/10 rounded-xl overflow-hidden transition-all hover:border-accent/40 hover:bg-white/[0.05]"
              >
                <div className="relative aspect-square">
                  {thumb && (
                    <img
                      src={thumb}
                      alt=""
                      className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                      loading="lazy"
                    />
                  )}
                  <div className="absolute inset-0 bg-gradient-to-t from-black/80 via-black/20 to-transparent" />
                </div>
                <div className="p-4">
                  <h3 className="font-medium text-fg truncate mb-1">{category.title}</h3>
                  <p className="text-sm text-muted truncate">{category.playlists.length} playlists</p>
                </div>
              </Link>
            )
          })}
        </div>
      </section>
    </div>
  )
}
