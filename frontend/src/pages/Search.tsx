import { useEffect, useMemo, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import { Cover } from '../components/song/Cover'
import {
  ArrowLeftIcon,
  ArrowRightIcon,
  CloseIcon,
  FireIcon,
  HeartIcon,
  Music2Icon,
  SearchIcon,
  TrendingIcon,
  PlayIcon,
} from '../components/ui/icons'
import { useLikedSong } from '../hooks/useLikedSong'
import { usePlayer } from '../context/PlayerContext'
import { mapYTSongsToSongs, searchAll, type YTSearchAllResponse } from '../services/ytMusicApi'
import { API_BASE } from '../config/api'
import type { Song } from '../types/song'

/**
 * Music search for SoftyFy.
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
  } catch (err: any) {
    console.error('Backend error:', err)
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
    library: 'Music'
  }
}

const HISTORY_KEY = 'softyfy:recent-searches'

type CatalogSuggestion = {
  label: string
  kind: 'artist' | 'song'
  browseId?: string
}

function readSearchHistory(): string[] {
  try {
    const value: unknown = JSON.parse(window.localStorage.getItem(HISTORY_KEY) ?? '[]')
    return Array.isArray(value)
      ? [...new Set(value.filter((item): item is string => typeof item === 'string' && !!item.trim()).map((item) => item.trim()))].slice(0, 8)
      : []
  } catch {
    return []
  }
}

const moods: { title: string; detail: string; query: string; tone: string; icon: ReactNode }[] = [
  { title: 'Bollywood', detail: 'Big screen energy', query: 'Bollywood hits', tone: 'sunset', icon: <FireIcon /> },
  { title: 'Hip-hop', detail: 'Bars on repeat', query: 'Hindi hip hop', tone: 'violet', icon: <Music2Icon /> },
  { title: 'Indie', detail: 'A little offbeat', query: 'Indian indie', tone: 'mint', icon: <TrendingIcon /> },
  { title: 'Punjabi', detail: 'Turn it all the way up', query: 'Punjabi hits', tone: 'blue', icon: <Music2Icon /> },
]

export function SearchPage() {
  const [searchParams] = useSearchParams()
  const urlQuery = (searchParams.get('q') ?? '').trim()
  const [query, setQuery] = useState(urlQuery)
  const [songs, setSongs] = useState<Song[]>([])
  const [artists, setArtists] = useState<YTSearchAllResponse['artists']>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [retryToken, setRetryToken] = useState(0)
  const [recentSearches, setRecentSearches] = useState(readSearchHistory)
  const inputRef = useRef<HTMLInputElement>(null)
  const navigate = useNavigate()
  const liveQuery = query.trim()
  const suggestionList = useMemo(() => {
    const normalizedQuery = liveQuery.toLocaleLowerCase().replace(/[^\p{L}\p{N}]/gu, '')
    if (!normalizedQuery) return []

    const candidates: CatalogSuggestion[] = [
      ...artists.map((artist) => ({ label: artist.name, kind: 'artist' as const, browseId: artist.browseId })),
      ...songs.map((song) => ({ label: song.title, kind: 'song' as const })),
    ]
    const seen = new Set<string>()
    return candidates
      .map((candidate, index) => {
        const normalizedLabel = candidate.label.toLocaleLowerCase().replace(/[^\p{L}\p{N}]/gu, '')
        const words = candidate.label.toLocaleLowerCase().match(/[\p{L}\p{N}]+/gu) ?? []
        const matchRank = normalizedLabel === normalizedQuery ? 0
          : normalizedLabel.startsWith(normalizedQuery) ? 1
            : words.some((word) => word.startsWith(normalizedQuery)) ? 2
              : normalizedLabel.includes(normalizedQuery) ? 3
                : 4
        return { ...candidate, index, normalizedLabel, matchRank }
      })
      .filter((candidate) => {
        if (!candidate.normalizedLabel || candidate.matchRank === 4 || (candidate.matchRank === 0 && candidate.kind === 'song') || seen.has(candidate.normalizedLabel)) return false
        seen.add(candidate.normalizedLabel)
        return true
      })
      .sort((a, b) => a.matchRank - b.matchRank
        || (a.kind === b.kind ? 0 : a.kind === 'artist' ? -1 : 1)
        || a.index - b.index)
      .slice(0, 5)
  }, [artists, liveQuery, songs])

  useEffect(() => {
    setQuery(urlQuery)
  }, [urlQuery])

  useEffect(() => {
    let touchStartY: number | null = null

    const onTouchStart = (event: TouchEvent) => {
      if (document.activeElement !== inputRef.current || !event.touches[0]) {
        touchStartY = null
        return
      }
      const target = event.target
      if (target instanceof Element && target.closest('input, textarea, [contenteditable="true"]')) {
        touchStartY = null
        return
      }
      touchStartY = event.touches[0].clientY
    }

    const onTouchMove = (event: TouchEvent) => {
      if (touchStartY === null || document.activeElement !== inputRef.current || !event.touches[0]) return
      if (Math.abs(event.touches[0].clientY - touchStartY) >= 14) {
        inputRef.current?.blur()
        touchStartY = null
      }
    }

    const resetTouch = () => { touchStartY = null }
    document.addEventListener('touchstart', onTouchStart, { capture: true, passive: true })
    document.addEventListener('touchmove', onTouchMove, { capture: true, passive: true })
    document.addEventListener('touchend', resetTouch, true)
    document.addEventListener('touchcancel', resetTouch, true)

    return () => {
      document.removeEventListener('touchstart', onTouchStart, true)
      document.removeEventListener('touchmove', onTouchMove, true)
      document.removeEventListener('touchend', resetTouch, true)
      document.removeEventListener('touchcancel', resetTouch, true)
    }
  }, [])

  useEffect(() => {
    if (!liveQuery) {
      setSongs([])
      setArtists([])
      setLoading(false)
      setError(null)
      return
    }

    let cancelled = false
    const controller = new AbortController()
    setSongs([])
    setArtists([])
    setLoading(true)
    setError(null)
    const timer = window.setTimeout(() => {
      void searchAll(liveQuery, 10, controller.signal)
        .then((results) => {
          if (cancelled) return
          setSongs(mapYTSongsToSongs(results.songs))
          setArtists(results.artists.filter((artist) =>
            artist.browseId && artist.name.trim() && artist.name.toLocaleLowerCase() !== 'unknown artist',
          ))
        })
        .catch((searchError: unknown) => {
          if (cancelled || controller.signal.aborted) return
          console.error('[Search] Search error:', searchError)
          setSongs([])
          setArtists([])
          setError('Search could not finish. Check your connection and try again.')
        })
        .finally(() => { if (!cancelled) setLoading(false) })
    }, 320)

    return () => {
      cancelled = true
      window.clearTimeout(timer)
      controller.abort()
    }
  }, [liveQuery, retryToken])

  const rememberSearch = (term: string) => {
    const cleanTerm = term.trim()
    if (!cleanTerm) return
    const next = [cleanTerm, ...recentSearches.filter((item) => item.toLocaleLowerCase() !== cleanTerm.toLocaleLowerCase())].slice(0, 8)
    setRecentSearches(next)
    try { window.localStorage.setItem(HISTORY_KEY, JSON.stringify(next)) } catch { /* Storage can be unavailable. */ }
  }

  const chooseSearch = (term: string) => {
    const cleanTerm = term.trim()
    if (!cleanTerm) return
    inputRef.current?.blur()
    setQuery(cleanTerm)
    rememberSearch(cleanTerm)
    navigate(`/search?q=${encodeURIComponent(cleanTerm)}`, { replace: true })
  }

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    if (!liveQuery) return
    inputRef.current?.blur()
    rememberSearch(liveQuery)
    navigate(`/search?q=${encodeURIComponent(liveQuery)}`, { replace: true })
  }

  const handleClear = () => {
    setQuery('')
    setSongs([])
    setArtists([])
    setError(null)
    navigate('/search', { replace: true })
    inputRef.current?.focus()
  }

  const handleInputChange = (value: string) => {
    setQuery(value)
  }

  const openArtist = (browseId: string) => {
    inputRef.current?.blur()
    rememberSearch(liveQuery)
    navigate(`/search?q=${encodeURIComponent(liveQuery)}`, { replace: true })
    navigate(`/discover/artist/${encodeURIComponent(browseId)}`, { state: { searchQuery: liveQuery } })
  }

  const handleBack = () => {
    const historyState = window.history.state as { idx?: number } | null
    if (typeof historyState?.idx === 'number' && historyState.idx > 0) navigate(-1)
    else navigate('/')
  }

  const clearHistory = () => {
    setRecentSearches([])
    try { window.localStorage.removeItem(HISTORY_KEY) } catch { /* Storage can be unavailable. */ }
  }

  return (
    <div className={`sonic-page sonic-page--compact sf-search-page${liveQuery ? ' has-query' : ''}`}>
      <header className="sf-live-toolbar">
        <button type="button" className="sf-live-back" onClick={handleBack} aria-label="Back"><ArrowLeftIcon /></button>
        <form onSubmit={handleSubmit} className="sf-live-form" role="search">
          <SearchIcon className="sf-live-search-icon" aria-hidden="true" />
          <input
            ref={inputRef}
            type="search"
            value={query}
            onChange={(event) => handleInputChange(event.target.value)}
            placeholder="Songs, artists, lyrics..."
            aria-label="Search music"
            autoComplete="off"
            autoFocus
          />
          {query && <button type="button" className="sf-live-clear" onClick={handleClear} aria-label="Clear search"><CloseIcon /></button>}
        </form>
      </header>

      {liveQuery ? (
        <>
          {liveQuery && (
            <section className="sf-live-suggestions" aria-label="Search suggestions">
              <div className="sf-live-section-label">SUGGESTIONS</div>
              {suggestionList.map((suggestion) => (
                <button
                  key={`${suggestion.kind}:${suggestion.browseId ?? suggestion.label}`}
                  type="button"
                  className="sf-live-suggestion"
                  onClick={() => suggestion.kind === 'artist' && suggestion.browseId
                    ? openArtist(suggestion.browseId)
                    : chooseSearch(suggestion.label)}
                >
                  {suggestion.kind === 'artist' ? <SearchIcon /> : <Music2Icon />}
                  <span>{suggestion.label}</span>
                  <ArrowRightIcon className="sf-live-suggestion-arrow" />
                </button>
              ))}
            </section>
          )}

          {!loading && artists.length > 0 && (
            <section className="sf-live-artists" aria-label="Artist profiles">
              <div className="sf-live-results-heading"><span>ARTISTS</span><small>{artists.length} profiles</small></div>
              <div className="sf-live-artist-list">
                {artists.map((artist) => {
                  const avatar = artist.thumbnails[artist.thumbnails.length - 1]?.url || artist.thumbnails[0]?.url || ''
                  return (
                    <button key={artist.browseId} type="button" className="sf-live-artist" onClick={() => openArtist(artist.browseId)} aria-label={`Open ${artist.name} artist profile`}>
                      <Cover src={avatar} alt="" width={128} className="sf-live-artist-avatar" />
                      <span className="sf-live-artist-copy"><strong>{artist.name}</strong><small>Artist · View profile</small></span>
                      <ArrowRightIcon />
                    </button>
                  )
                })}
              </div>
            </section>
          )}

          {(loading || error || songs.length > 0 || artists.length === 0) && (
            <section className="sf-live-results" aria-label="Songs" aria-busy={loading}>
              <div className="sf-live-results-heading">
                <span>SONGS</span>
                {loading && <i className="sf-live-loader" aria-label="Searching" />}
                {!loading && !error && songs.length > 0 && <small>{songs.length} results</small>}
              </div>

              {loading && <div className="sf-live-skeletons" role="status" aria-label="Loading songs">{[0, 1, 2, 3, 4].map((item) => <div className="sf-live-skeleton" key={item}><i /><span><b /><small /></span></div>)}</div>}
              {!loading && error && <div className="sf-live-error" role="alert"><span>{error}</span><button type="button" onClick={() => setRetryToken((value) => value + 1)}>Retry</button></div>}
              {!loading && !error && songs.map((song) => <SearchResultRow key={song.id} song={song} queue={songs} />)}
              {!loading && !error && songs.length === 0 && artists.length === 0 && (
                <div className="sf-live-empty" role="status">
                  <span>No matches found for “{liveQuery}”</span>
                  <small>Try another song title or singer</small>
                </div>
              )}
            </section>
          )}
        </>
      ) : (
        <>
          {recentSearches.length > 0 && (
            <section className="sf-live-recent" aria-labelledby="sf-recent-title">
              <div className="sf-live-recent-heading"><h2 id="sf-recent-title">Recent searches</h2><button type="button" onClick={clearHistory}>Clear</button></div>
              {recentSearches.slice(0, 5).map((recent) => (
                <button key={recent} type="button" className="sf-live-suggestion" onClick={() => chooseSearch(recent)}>
                  <SearchIcon /><span>{recent}</span><ArrowRightIcon className="sf-live-suggestion-arrow" />
                </button>
              ))}
            </section>
          )}

          <section className="sf-search-moods" aria-labelledby="sf-search-moods-title">
            <div className="sf-search-section-heading">
              <div><span>START SOMEWHERE</span><h2 id="sf-search-moods-title">Explore your mood</h2></div>
              <span className="sf-search-heading-orbit" aria-hidden="true">✳</span>
            </div>
            <div className="sf-search-mood-grid">
              {moods.map((mood, index) => (
                <button key={mood.title} type="button" className={`sf-search-mood-card sf-search-mood-card--${mood.tone}`} onClick={() => chooseSearch(mood.query)}>
                  <span className="sf-search-mood-number">0{index + 1}</span>
                  <span className="sf-search-mood-icon">{mood.icon}</span>
                  <strong>{mood.title}</strong>
                  <span className="sf-search-mood-detail">{mood.detail}</span>
                  <span className="sf-search-mood-arrow" aria-hidden="true"><ArrowRightIcon /></span>
                </button>
              ))}
            </div>
          </section>
        </>
      )}
    </div>
  )
}

function SearchResultRow({ song, queue }: { song: Song; queue: Song[] }) {
  const { playSong, currentSong, status, togglePlay } = usePlayer()
  const { liked, toggleLiked } = useLikedSong(song.id, song)
  const isCurrent = currentSong?.id === song.id
  const isPlaying = isCurrent && status === 'playing'
  const play = () => {
    const focusedElement = document.activeElement
    if (focusedElement instanceof HTMLInputElement && focusedElement.type === 'search') focusedElement.blur()
    if (isCurrent) togglePlay()
    else playSong(song, queue, 'recommendations')
  }

  return (
    <div className={`sf-live-result${isCurrent ? ' is-current' : ''}`}>
      <button type="button" className="sf-live-result-main" onClick={play} aria-label={`${isPlaying ? 'Pause' : 'Play'} ${song.title} by ${song.artist}`}>
        <Cover src={song.coverSrc} alt="" width={120} className="sf-live-result-cover" />
        <span className="sf-live-result-copy"><strong>{song.title}</strong><span>Song · {song.artist}</span></span>
        <span className="sf-live-result-play" aria-hidden="true">{isPlaying ? <span className="sf-live-eq"><i /><i /><i /></span> : <PlayIcon />}</span>
      </button>
      <button type="button" className={`sf-live-result-like${liked ? ' is-liked' : ''}`} onClick={toggleLiked} aria-label={liked ? `Unlike ${song.title}` : `Like ${song.title}`} aria-pressed={liked}>
        <HeartIcon />
      </button>
    </div>
  )
}
