import { useEffect, useMemo, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { SongList } from '../components/song/SongList'
import { SearchIcon } from '../components/ui/icons'
import { searchSongs } from '../services/ytMusicApi'
import { LIBRARIES, SONGS } from '../data/songs'
import type { Song } from '../types/song'

function matches(song: Song, query: string): boolean {
  const q = query.trim().toLowerCase()
  if (!q) return false
  return song.title.toLowerCase().includes(q) ||
    song.artist.toLowerCase().includes(q) ||
    (song.album ?? '').toLowerCase().includes(q) ||
    song.library.toLowerCase().includes(q)
}

export function SearchPage() {
  const [searchParams] = useSearchParams()
  const initialQ = searchParams.get('q') ?? ''
  const [query, setQuery] = useState(initialQ)
  const [ytSongs, setYTSongs] = useState<Song[]>([])
  const [ytLoading, setYTLoading] = useState(false)
  const [ytError, setYTError] = useState<string | null>(null)
  const navigate = useNavigate()

  // Memoized results from local library (static SONGS data)
  const localResults = useMemo(() => {
    return SONGS.filter((song) => matches(song, query))
  }, [query])

  const runSearch = async (q: string) => {
    const term = q.trim()
    if (!term) return
    setYTLoading(true)
    setYTError(null)
    try {
      const results = await searchSongs(term, 20)
      setYTSongs(results)
    } catch (err: any) {
      console.error('[Search] Search error:', err)
      setYTError(err.message || 'Search failed')
      setYTSongs([])
    } finally {
      setYTLoading(false)
    }
  }

  // Auto-run when opened from desktop topbar (?q=...)
  useEffect(() => {
    const q = (searchParams.get('q') ?? '').trim()
    setQuery(q)
    if (q) {
      void runSearch(q)
    } else {
      setYTSongs([])
      setYTError(null)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [searchParams])

  // Search YouTube Music when query changes
  const handleSearch = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!query.trim()) return
    navigate(`/search?q=${encodeURIComponent(query.trim())}`, { replace: true })
    await runSearch(query)
  }

  const handleClear = () => {
    setQuery('')
    setYTSongs([])
    setYTError(null)
    navigate('/search', { replace: true })
  }

  return (
    <div className="sonic-page sonic-page--compact">
      <header>
        <p className="sonic-eyebrow">Find a feeling</p>
        <h1 className="sonic-page-title mt-3">Search music</h1>
        <p className="sonic-page-intro">Search YouTube Music and your local collection — Bollywood, rap, trending, anything.</p>
      </header>

      <form onSubmit={handleSearch} className="sonic-search-box">
        <SearchIcon aria-hidden="true" />
        <input
          type="search"
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          placeholder="Search songs, artists, Bollywood, rap..."
          className="sonic-search-input"
        />
        {query && (
          <button type="button" onClick={handleClear} className="sonic-search-clear" aria-label="Clear search">
            <span>×</span>
          </button>
        )}
        <button type="submit" className="sonic-search-clear" aria-label="Search" style={{ marginLeft: 6, fontSize: 12, fontWeight: 700 }}>
          Go
        </button>
      </form>

      {ytLoading && <div className="text-center py-4 text-accent">Searching YouTube Music...</div>}

      {ytError && (
        <div className="sonic-empty" role="alert">
          <div>
            <strong>Search failed</strong>
            <p>{ytError}</p>
          </div>
        </div>
      )}

      {ytSongs.length > 0 && (
        <section className="mt-6" aria-label="YouTube Music results">
          <div className="sonic-section-head mb-3">
            <div>
              <p className="sonic-eyebrow">YouTube Music</p>
              <h2>From YouTube Music</h2>
            </div>
            <p className="sonic-result-meta">{ytSongs.length} {ytSongs.length === 1 ? 'track' : 'tracks'}</p>
          </div>
          <SongList songs={ytSongs} queue={ytSongs} showIndex={false} />
        </section>
      )}

      {localResults.length > 0 && (
        <section className="mt-6" aria-label="Local archive results">
          <div className="sonic-section-head mb-3">
            <div>
              <p className="sonic-eyebrow">Matches in your archive</p>
              <h2>Tracks that found you</h2>
            </div>
            <p className="sonic-result-meta">{localResults.length} {localResults.length === 1 ? 'track' : 'tracks'}</p>
          </div>
          <SongList songs={localResults} queue={localResults} showIndex={false} />
        </section>
      )}

      {!query.trim() && ytSongs.length === 0 && localResults.length === 0 && (
        <section className="mt-8" aria-labelledby="browse-collections">
          <div className="sonic-section-head">
            <div>
              <p className="sonic-eyebrow">Start somewhere familiar</p>
              <h2 id="browse-collections">Browse collections</h2>
            </div>
          </div>
          <div className="flex flex-wrap gap-2 mt-4">
            {LIBRARIES.map((name, index) => (
              <button
                key={name}
                type="button"
                onClick={() => navigate(`/library?album=${encodeURIComponent(name)}`)}
                className="border border-white/10 bg-white/[0.025] px-4 py-3 text-left transition-colors hover:border-accent/40 hover:bg-white/[0.05]"
              >
                <span className="mr-3 text-[9px] tracking-[.14em] text-accent">{String(index + 1).padStart(2, '0')}</span>
                <span className="text-sm text-fg">{name}</span>
              </button>
            ))}
          </div>
        </section>
      )}
    </div>
  )
}
