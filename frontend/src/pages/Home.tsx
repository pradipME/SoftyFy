import { useEffect, useMemo, useRef, useState } from 'react'
import { motion, type Variants } from 'framer-motion'
import { Link, useNavigate } from 'react-router-dom'
import { Cover } from '../components/song/Cover'
import { PlayIcon } from '../components/ui/icons'
import { RoomLiveIndicator } from '../components/listening/RoomLiveIndicator'
import { usePlayer } from '../context/PlayerContext'
import { formatPlaybackTime } from '../lib/format'
import { getCharts, mapYTSongsToSongs, searchAll, searchSongs, type YTSearchAllResponse } from '../services/ytMusicApi'
import type { Song } from '../types/song'

const stagger: Variants = {
  hidden: {},
  show: { transition: { staggerChildren: 0.045, delayChildren: 0.025 } },
}

const cardReveal: Variants = {
  hidden: { opacity: 0, y: 16 },
  show: { opacity: 1, y: 0, transition: { duration: 0.38, ease: 'easeOut' } },
}

const sectionReveal: Variants = {
  hidden: { opacity: 0, y: 16 },
  show: { opacity: 1, y: 0, transition: { duration: 0.4, ease: 'easeOut' } },
}

type Filter = 'all' | 'trending' | 'bollywood' | 'english' | 'dhh' | 'lofi' | 'new'
type YTSection = { id: string; eyebrow: string; title: string; songs: Song[]; tag: Filter }
type HomeMoreQuery = Pick<YTSection, 'id' | 'eyebrow' | 'title' | 'tag'> & { query: string }
type HomeRefreshMemory = { sections: Record<string, string[]>; queries: Record<string, string> }
type YTHomeAlbum = YTSearchAllResponse['albums'][number]
type YTHomeAlbumShelf = { id: string; eyebrow: string; title: string; tag: Filter; albums: YTHomeAlbum[] }

const HOME_REFRESH_MEMORY_KEY = 'softyfy-home-refresh-v1'
const RETAINED_HOME_MORE_PAGES = 2

const FILTERS: { key: Filter; label: string }[] = [
  { key: 'all', label: 'For you' },
  { key: 'trending', label: 'Trending' },
  { key: 'bollywood', label: 'Bollywood' },
  { key: 'lofi', label: 'Lofi' },
  { key: 'new', label: 'New' },
  { key: 'dhh', label: 'DHH' },
  { key: 'english', label: 'English' },
]

const HOME_MORE_BATCHES: HomeMoreQuery[][] = [
  [
    { id: 'more-romance', eyebrow: 'Bollywood love', title: 'Romantic Bollywood', tag: 'bollywood', query: 'romantic bollywood songs 2026' },
    { id: 'more-punjabi', eyebrow: 'Punjabi hits', title: 'Punjabi pop', tag: 'trending', query: 'punjabi pop hits 2026' },
    { id: 'more-indie', eyebrow: 'Independent sounds', title: 'Indian indie', tag: 'new', query: 'indian indie music latest songs' },
  ],
  [
    { id: 'more-party', eyebrow: 'Turn it up', title: 'Bollywood party', tag: 'bollywood', query: 'latest bollywood party songs' },
    { id: 'more-rap', eyebrow: 'Bars & beats', title: 'Hindi rap', tag: 'dhh', query: 'best hindi rap songs 2026' },
    { id: 'more-global-pop', eyebrow: 'Around the world', title: 'Global pop', tag: 'english', query: 'global pop hits 2026' },
  ],
  [
    { id: 'more-new-films', eyebrow: 'New releases', title: 'Fresh film songs', tag: 'new', query: 'new hindi movie songs 2026' },
    { id: 'more-dhh', eyebrow: 'Desi Hip Hop', title: 'New Indian rap', tag: 'dhh', query: 'new indian rap songs 2026' },
    { id: 'more-english-dance', eyebrow: 'Feel good', title: 'Pop for the drive', tag: 'english', query: 'upbeat english pop songs 2026' },
  ],
  [
    { id: 'more-evergreen', eyebrow: 'All-time favorites', title: 'Evergreen Hindi', tag: 'bollywood', query: 'evergreen hindi songs hits' },
    { id: 'more-punjabi-new', eyebrow: 'Fresh Punjabi', title: 'New Punjabi songs', tag: 'new', query: 'new punjabi songs 2026' },
    { id: 'more-alt-pop', eyebrow: 'New discoveries', title: 'Alternative pop', tag: 'english', query: 'alternative pop songs 2026' },
  ],
  [
    { id: 'more-chill', eyebrow: 'Easy listening', title: 'Trending Hindi chill', tag: 'trending', query: 'trending Hindi chill songs 2026' },
    { id: 'more-hip-hop', eyebrow: 'Underground', title: 'Desi hip hop picks', tag: 'dhh', query: 'underground desi hip hop songs' },
    { id: 'more-pop-rock', eyebrow: 'Guitars & hooks', title: 'English pop rock', tag: 'english', query: 'english pop rock hits 2026' },
  ],
]

function dedupeSongs(songs: Song[]): Song[] {
  const seen = new Set<string>()
  const out: Song[] = []
  for (const s of songs) {
    const k = s.videoId || s.id
    if (seen.has(k)) continue
    seen.add(k)
    out.push(s)
  }
  return out
}

function isBhojpuriSong(song: Song): boolean {
  const text = `${song.title} ${song.artist} ${song.album ?? ''}`.toLowerCase()
  return (
    text.includes('bhojpuri') ||
    text.includes('भोजपुरी') ||
    text.includes('pawan singh') ||
    text.includes('khesari') ||
    text.includes('shilpi raj') ||
    text.includes('arvind akela')
  )
}

function cleanSongs(songs: Song[]): Song[] {
  return dedupeSongs(songs).filter((s) => !isBhojpuriSong(s))
}

function readHomeRefreshMemory(): HomeRefreshMemory {
  const empty: HomeRefreshMemory = { sections: {}, queries: {} }
  try {
    const raw = window.sessionStorage.getItem(HOME_REFRESH_MEMORY_KEY)
    if (!raw) return empty
    const value = JSON.parse(raw) as Partial<HomeRefreshMemory>
    return {
      sections: value.sections && typeof value.sections === 'object' ? value.sections : {},
      queries: value.queries && typeof value.queries === 'object' ? value.queries : {},
    }
  } catch {
    return empty
  }
}

function saveHomeRefreshMemory(memory: HomeRefreshMemory) {
  try {
    const latest = readHomeRefreshMemory()
    window.sessionStorage.setItem(HOME_REFRESH_MEMORY_KEY, JSON.stringify({
      sections: { ...latest.sections, ...memory.sections },
      queries: { ...latest.queries, ...memory.queries },
    }))
  } catch {
    // Home still works when browser storage is unavailable.
  }
}

function nextHomeQuery(topic: string, choices: string[], memory: HomeRefreshMemory): string {
  const previous = memory.queries[topic]
  const alternatives = choices.filter((query) => query !== previous)
  const pool = alternatives.length > 0 ? alternatives : choices
  const query = pool[Math.floor(Math.random() * pool.length)]
  memory.queries[topic] = query
  return query
}

function selectHomeSongs(id: string, songs: Song[], memory: HomeRefreshMemory, seen: Set<string>): Song[] {
  const unique = cleanSongs(songs).filter((song) => !seen.has(song.videoId || song.id))
  const previousIds = new Set(memory.sections[id] ?? [])
  // Keep the music service's relevance order; refresh-query rotation and the
  // previous-song memory provide variety without randomizing weak matches up.
  const fresh = unique.filter((song) => !previousIds.has(song.videoId || song.id))
  const returning = unique.filter((song) => previousIds.has(song.videoId || song.id))
  const selected = [...fresh, ...returning].slice(0, 18)
  selected.forEach((song) => seen.add(song.videoId || song.id))
  if (selected.length > 0) memory.sections[id] = selected.map((song) => song.videoId || song.id)
  return selected
}

function interleaveHomeSongs(pools: Song[][], limit: number): Song[] {
  const selected: Song[] = []
  const seen = new Set<string>()
  const cursors = pools.map(() => 0)

  while (selected.length < limit) {
    let added = false
    for (let poolIndex = 0; poolIndex < pools.length && selected.length < limit; poolIndex += 1) {
      const pool = pools[poolIndex]
      let cursor = cursors[poolIndex]
      while (cursor < pool.length) {
        const song = pool[cursor]
        cursor += 1
        const id = song.videoId || song.id
        if (seen.has(id)) continue
        seen.add(id)
        selected.push(song)
        added = true
        break
      }
      cursors[poolIndex] = cursor
    }
    if (!added) break
  }

  return selected
}

let homeSectionsCache: YTSection[] | null = null
let homeSectionsRequest: Promise<YTSection[]> | null = null
let homeMoreCache: YTSection[][] = []
let homeAlbumShelvesCache: YTHomeAlbumShelf[] | null = null
let homeAlbumShelvesRequest: Promise<YTHomeAlbumShelf[]> | null = null

const HOME_ALBUM_SHELVES: Array<Pick<YTHomeAlbumShelf, 'id' | 'eyebrow' | 'title' | 'tag'> & { queries: string[] }> = [
  {
    id: 'albums-hindi', eyebrow: 'Made for Hindi music', title: 'Popular Hindi albums', tag: 'bollywood',
    queries: ['popular Hindi film albums Bollywood', 'best Hindi movie albums', 'classic and popular Bollywood albums'],
  },
  {
    id: 'albums-lofi', eyebrow: 'Slow it down', title: 'Hindi lofi albums', tag: 'lofi',
    queries: ['Hindi lofi albums chill beats', 'Indian lofi music albums', 'Hindi lo-fi chill album'],
  },
  {
    id: 'albums-rap', eyebrow: 'Desi hip hop', title: 'Rap albums', tag: 'dhh',
    queries: ['Indian hip hop rap albums', 'popular Hindi rap albums', 'Desi hip hop albums India'],
  },
]

function getHomeAlbumShelves(): Promise<YTHomeAlbumShelf[]> {
  if (homeAlbumShelvesCache !== null) return Promise.resolve(homeAlbumShelvesCache)
  if (homeAlbumShelvesRequest) return homeAlbumShelvesRequest

  const refreshMemory = readHomeRefreshMemory()
  homeAlbumShelvesRequest = Promise.allSettled(HOME_ALBUM_SHELVES.map((shelf) =>
    searchAll(nextHomeQuery(shelf.id, shelf.queries, refreshMemory), 16),
  ))
    .then((results) => results.flatMap((result, index) => {
      if (result.status !== 'fulfilled') return []
      const shelf = HOME_ALBUM_SHELVES[index]
      const seen = new Set<string>()
      const albums = result.value.albums.filter((album) => {
        if (!album.browseId || !album.title || seen.has(album.browseId)) return false
        seen.add(album.browseId)
        return true
      }).slice(0, 12)
      return albums.length > 0 ? [{ ...shelf, albums }] : []
    }))
    .then((shelves) => {
      homeAlbumShelvesCache = shelves
      saveHomeRefreshMemory(refreshMemory)
      return shelves
    })
    .catch((err) => {
      console.warn('[Home] Could not load album shelves', err)
      return []
    })
    .finally(() => { homeAlbumShelvesRequest = null })

  return homeAlbumShelvesRequest
}

function getHomeSections(): Promise<YTSection[]> {
  if (homeSectionsCache !== null) return Promise.resolve(homeSectionsCache)
  if (homeSectionsRequest) return homeSectionsRequest

  const refreshMemory = readHomeRefreshMemory()
  homeSectionsRequest = (async () => {
    const [chartsRes, trendingRes, bollywoodRes, newRes, dhhRes, englishRes, lofiRes] = await Promise.allSettled([
      getCharts(),
      searchSongs(nextHomeQuery('trending', [
        'top trending songs India 2026', 'viral Hindi songs India 2026', 'popular Indian songs this week', 'trending Bollywood and Punjabi songs',
      ], refreshMemory), 30),
      searchSongs(nextHomeQuery('bollywood', [
        'latest Bollywood film songs 2026', 'new Hindi movie soundtrack songs', 'popular Bollywood songs 2025 2026', 'latest Hindi film music India',
      ], refreshMemory), 30),
      searchSongs(nextHomeQuery('new', [
        'new music releases India 2026 songs', 'new Hindi songs released this week', 'latest Indian pop releases 2026', 'new Punjabi songs 2026 official audio',
      ], refreshMemory), 30),
      searchSongs(nextHomeQuery('dhh', [
        'Indian hip hop songs 2026', 'new Desi hip hop releases', 'top Indian rap songs 2026', 'Hindi rap hits India',
      ], refreshMemory), 30),
      searchSongs(nextHomeQuery('english', [
        'global English pop hits 2026', 'trending international pop songs', 'popular English songs worldwide 2026', 'new global pop releases 2026',
      ], refreshMemory), 30),
      searchSongs(nextHomeQuery('lofi', [
        'Hindi lofi songs chill', 'Indian lofi hits Hindi', 'Hindi lofi mix popular songs', 'relaxing Bollywood lofi songs',
      ], refreshMemory), 30),
    ])

    const next: YTSection[] = []
    const seen = new Set<string>()
    const push = (id: string, eyebrow: string, title: string, tag: Filter, songs: Song[]) => {
      const selected = selectHomeSongs(id, songs, refreshMemory, seen)
      if (selected.length > 0) {
        next.push({ id, eyebrow, title, songs: selected, tag })
      }
    }

    if (chartsRes.status === 'fulfilled') {
      const charts = chartsRes.value
      const chartSongs = cleanSongs(mapYTSongsToSongs([
        ...(charts.trending ?? []),
        ...(charts.topSongs ?? []),
        ...(charts.viral ?? []),
      ]))
      push('yt-charts', 'Trending charts', 'Top music right now', 'trending', chartSongs)
    }

    const fromSearch = (r: PromiseSettledResult<Song[]>) => (r.status === 'fulfilled' ? r.value : [])
    push('yt-trending', 'Trending now', 'Trending in India', 'trending', fromSearch(trendingRes))
    push('yt-new', 'Fresh drops', 'New music', 'new', fromSearch(newRes))
    push('yt-bollywood', 'Bollywood', 'New Bollywood trending', 'bollywood', fromSearch(bollywoodRes))
    push('yt-dhh', 'Desi Hip Hop', 'DHH on the rise', 'dhh', fromSearch(dhhRes))
    push('yt-lofi', 'Take it slow', 'Lofi for the moment', 'lofi', fromSearch(lofiRes))
    push('yt-english', 'Global', 'Trending English hits', 'english', fromSearch(englishRes))

    return next
  })()
    .catch((err) => {
      console.error('[Home] Failed to load YT sections', err)
      return []
    })
    .then((sections) => {
      homeSectionsCache = sections
      saveHomeRefreshMemory(refreshMemory)
      return sections
    })
    .finally(() => { homeSectionsRequest = null })

  return homeSectionsRequest
}

function HomeAlbumCard({ album }: { album: YTHomeAlbum }) {
  const cover = album.thumbnails[2]?.url || album.thumbnails[1]?.url || album.thumbnails[0]?.url
  const artists = album.artists.map((artist) => artist.name).filter(Boolean).join(', ')
  const meta = [artists, album.year].filter(Boolean).join(' · ')

  return (
    <Link to={`/discover/album/${encodeURIComponent(album.browseId)}`} className="metro-album-card" aria-label={`${album.title}${artists ? ` by ${artists}` : ''}`}>
      <Cover src={cover || ''} alt="" className="metro-album-cover" width={400} />
      <strong>{album.title}</strong>
      <span>{meta || album.type || 'Album'}</span>
    </Link>
  )
}

async function getMoreHomeSections(page: number, currentSections: YTSection[]): Promise<YTSection[]> {
  const batch = HOME_MORE_BATCHES[page]
  if (!batch) return []

  const refreshMemory = readHomeRefreshMemory()
  try {
    const results = await Promise.allSettled(batch.map((item) => searchSongs(item.query, 30)))
    const seen = new Set(currentSections.flatMap((section) => section.songs.map((song) => song.videoId || song.id)))
    const more: YTSection[] = []

    results.forEach((result, index) => {
      if (result.status !== 'fulfilled') return
      const item = batch[index]
      const songs = selectHomeSongs(item.id, result.value, refreshMemory, seen)
      if (songs.length > 0) {
        more.push({ id: item.id, eyebrow: item.eyebrow, title: item.title, tag: item.tag, songs })
      }
    })

    if (more.length > 0) saveHomeRefreshMemory(refreshMemory)
    return more
  } catch (err) {
    console.error('[Home] Failed to load more YT sections', err)
    return []
  }
}

function HomeLoadingState() {
  return (
    <motion.section className="metro-home-loading" aria-label="Loading home recommendations" aria-busy="true" variants={sectionReveal}>
      <div className="metro-home-loading-intro">
        <span className="metro-home-loading-equalizer" aria-hidden="true"><i /><i /><i /><i /></span>
        <div className="metro-home-loading-copy">
          <p className="sonic-eyebrow">YOUR HOME MIX</p>
          <h2>Curating a mix for you</h2>
          <span className="metro-home-loading-status"><i /> Finding your next favorites</span>
        </div>
        <span className="metro-home-loading-orbit" aria-hidden="true" />
      </div>

      <div className="metro-home-loading-quick" aria-hidden="true">
        {Array.from({ length: 4 }, (_, index) => (
          <div className="metro-home-loading-quick-card" key={index}>
            <span className="metro-home-skeleton metro-home-skeleton-cover shimmer" />
            <span className="metro-home-loading-lines">
              <i className="metro-home-skeleton shimmer" />
              <i className="metro-home-skeleton metro-home-skeleton-line-short shimmer" />
            </span>
          </div>
        ))}
      </div>

      {[0, 1].map((shelf) => (
        <div className="metro-home-loading-shelf" key={shelf} aria-hidden="true">
          <div className="metro-home-loading-shelf-heading">
            <span className="metro-home-skeleton metro-home-skeleton-eyebrow shimmer" />
            <span className="metro-home-skeleton metro-home-skeleton-title shimmer" />
          </div>
          <div className="metro-home-loading-covers">
            {[0, 1, 2].map((card) => (
              <span className="metro-home-loading-song" key={card}>
                <i className="metro-home-skeleton metro-home-skeleton-art shimmer" />
                <i className="metro-home-skeleton metro-home-skeleton-song-title shimmer" />
                <i className="metro-home-skeleton metro-home-skeleton-song-artist shimmer" />
              </span>
            ))}
          </div>
        </div>
      ))}
      <span className="sr-only" role="status">Curating your home recommendations</span>
    </motion.section>
  )
}

export function HomePage() {
  const navigate = useNavigate()
  const { currentSong, status, playSong } = usePlayer()
  const loadMoreRef = useRef<HTMLDivElement>(null)
  const loadingMoreRef = useRef(false)
  const morePageRef = useRef(homeMoreCache.length)
  const [ytSections, setYtSections] = useState<YTSection[]>(() => [
    ...(homeSectionsCache ?? []),
    ...homeMoreCache.slice(0, RETAINED_HOME_MORE_PAGES).flat(),
  ])
  const sectionsRef = useRef(ytSections)
  sectionsRef.current = ytSections
  const [ytLoading, setYtLoading] = useState(() => homeSectionsCache === null)
  const [albumShelves, setAlbumShelves] = useState<YTHomeAlbumShelf[]>(() => homeAlbumShelvesCache ?? [])
  const [loadingMore, setLoadingMore] = useState(false)
  const [hasMore, setHasMore] = useState(() => homeMoreCache.length < HOME_MORE_BATCHES.length)
  const [filter, setFilter] = useState<Filter>('all')

  useEffect(() => {
    let cancelled = false
    getHomeSections().then((sections) => {
      if (!cancelled) {
        setYtSections(sections)
        setYtLoading(false)
      }
    })
    return () => { cancelled = true }
  }, [])

  useEffect(() => {
    let cancelled = false
    getHomeAlbumShelves().then((shelves) => {
      if (!cancelled) setAlbumShelves(shelves)
    })
    return () => { cancelled = true }
  }, [])

  useEffect(() => {
    const target = loadMoreRef.current
    if (ytLoading || !hasMore || !target || typeof IntersectionObserver === 'undefined') return

    let disposed = false
    const observer = new IntersectionObserver((entries) => {
      if (!entries.some((entry) => entry.isIntersecting) || loadingMoreRef.current) return
      const page = morePageRef.current
      if (page >= HOME_MORE_BATCHES.length) {
        setHasMore(false)
        return
      }

      loadingMoreRef.current = true
      setLoadingMore(true)
      getMoreHomeSections(page, sectionsRef.current)
        .then((sections) => {
          if (disposed) return
          if (page < RETAINED_HOME_MORE_PAGES) homeMoreCache[page] = sections
          if (sections.length > 0) {
            const nextSections = [...sectionsRef.current, ...sections]
            sectionsRef.current = nextSections
            setYtSections(nextSections)
          }
          morePageRef.current = page + 1
          setHasMore(morePageRef.current < HOME_MORE_BATCHES.length)
        })
        .finally(() => {
          loadingMoreRef.current = false
          if (disposed) return
          setLoadingMore(false)
          observer.unobserve(target)
          window.requestAnimationFrame(() => {
            if (!disposed && morePageRef.current < HOME_MORE_BATCHES.length) observer.observe(target)
          })
        })
    }, { rootMargin: '600px 0px' })

    observer.observe(target)
    return () => {
      disposed = true
      observer.disconnect()
    }
  }, [ytLoading, hasMore])

  const heroSongs = useMemo(() => {
    const matchingSections = filter === 'all' ? ytSections : ytSections.filter((s) => s.tag === filter)
    const sectionPools = filter === 'all'
      ? (['trending', 'bollywood', 'new', 'dhh', 'lofi', 'english'] as const).map((tag) =>
          matchingSections.filter((section) => section.tag === tag).map((section) => section.songs),
        )
      : [matchingSections.map((section) => section.songs)]
    const pools = sectionPools.map((sources) => interleaveHomeSongs(sources, 90))
    return interleaveHomeSongs(pools.map(cleanSongs), 9)
  }, [ytSections, filter])

  const visibleSections = useMemo(() => {
    if (filter === 'all') return ytSections
    return ytSections.filter((s) => s.tag === filter)
  }, [ytSections, filter])

  const visibleAlbumShelves = useMemo(() => {
    if (filter === 'all') return albumShelves
    return albumShelves.filter((shelf) => shelf.tag === filter)
  }, [albumShelves, filter])

  return (
    <motion.div className="sonic-page sonic-page--home metro-home" initial="hidden" animate="show" variants={stagger}>
      <RoomLiveIndicator variant="home" />
      <motion.section className="metro-chips" aria-label="Filters" variants={sectionReveal}>
        {FILTERS.map((f) => (
          <button
            key={f.key}
            type="button"
            className={`metro-chip${filter === f.key ? ' is-selected' : ''}`}
            onClick={() => setFilter(f.key)}
          >
            {f.label}
          </button>
        ))}
      </motion.section>

      {ytLoading && ytSections.length === 0 && (
        <>
          <div className="metro-home-loading-mobile"><HomeLoadingState /></div>
          <motion.section className="metro-home-loading-desktop" variants={sectionReveal} aria-label="Loading music recommendations">
            <div className="metro-section-heading">
              <div><p className="sonic-eyebrow">Your mix</p><h2>Loading fresh tracks...</h2></div>
            </div>
            <p className="text-muted text-sm">Fetching trending Bollywood, DHH & English hits.</p>
          </motion.section>
        </>
      )}

      {!ytLoading && heroSongs.length > 0 && (
        <motion.section aria-labelledby="quick-picks-yt" variants={sectionReveal}>
          <div className="metro-section-heading">
            <div>
              <p className="sonic-eyebrow">Quick picks</p>
              <h2 id="quick-picks-yt">{filter === 'all' ? 'Trending for you' : (FILTERS.find(f => f.key === filter)?.label ?? 'Trending')}</h2>
            </div>
            <motion.button type="button" className="metro-more" onClick={() => navigate('/search')} aria-label="Search more" whileTap={{ scale: 0.88, rotate: 18 }}>…</motion.button>
          </div>
          <motion.div className="metro-quick-grid" variants={stagger} initial="hidden" animate="show">
            {heroSongs.map((song) => {
              const isCurrent = currentSong?.id === song.id
              const playing = isCurrent && status === 'playing'
              const loading = isCurrent && status === 'loading'
              return (
                <motion.button key={`hero-${song.id}`} type="button" className={`metro-quick-item${isCurrent ? ' is-current' : ''}${loading ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.97 }} onClick={() => playSong(song, heroSongs, 'recommendations')} aria-busy={loading}>
                  <Cover src={song.coverSrc} alt="" className="metro-quick-cover" width={200} />
                  <span className="metro-quick-overlay metro-quick-copy">
                    <strong>{song.title}</strong>
                    <span>{song.artist}</span>
                  </span>
                  {loading ? (
                    <span className="metro-card-loading" aria-label="Loading"><span className="metro-card-spinner" /></span>
                  ) : playing ? (
                    <span className="metro-playing-bars" aria-hidden="true"><i /><i /><i /></span>
                  ) : (
                    <span className="metro-quick-play" aria-hidden="true"><PlayIcon /></span>
                  )}
                </motion.button>
              )
            })}
          </motion.div>
        </motion.section>
      )}

      {visibleAlbumShelves.map((shelf) => (
        <motion.section key={shelf.id} aria-labelledby={shelf.id} variants={sectionReveal}>
          <div className="metro-section-heading">
            <div><p className="sonic-eyebrow">{shelf.eyebrow}</p><h2 id={shelf.id}>{shelf.title}</h2></div>
            <motion.button type="button" className="metro-more" onClick={() => navigate('/search')} aria-label={`Find more ${shelf.title.toLowerCase()}`} whileTap={{ scale: 0.88, rotate: 18 }}>…</motion.button>
          </div>
          <motion.div className="metro-horizontal-list" variants={stagger} initial="hidden" animate="show">
            {shelf.albums.map((album) => <HomeAlbumCard key={album.browseId} album={album} />)}
          </motion.div>
        </motion.section>
      ))}

      {visibleSections.map((section) => (
        <motion.section key={section.id} aria-labelledby={section.id} variants={sectionReveal}>
          <div className="metro-section-heading">
            <div><p className="sonic-eyebrow">{section.eyebrow}</p><h2 id={section.id}>{section.title}</h2></div>
            <motion.button type="button" className="metro-more" onClick={() => navigate('/search')} aria-label="Search more songs" whileTap={{ scale: 0.88, rotate: 18 }}>…</motion.button>
          </div>
          <motion.div className="metro-horizontal-list metro-song-shelf" variants={stagger} initial="hidden" animate="show">
            {section.songs.map((song) => {
              const isCurrent = currentSong?.id === song.id
              const loading = isCurrent && status === 'loading'
              const playing = isCurrent && status === 'playing'
              return (
                <motion.button key={`${section.id}-${song.id}`} type="button" className={`metro-song-card${isCurrent ? ' is-current' : ''}${loading ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.96 }} onClick={() => playSong(song, section.songs, 'recommendations')} aria-busy={loading}>
                  <motion.span className="metro-song-card-art" layoutId={`now-playing-art-${song.id}`}>
                    <Cover src={song.coverSrc} alt="" className="metro-song-cover" width={400} />
                    {loading && <span className="metro-card-loading metro-card-loading--cover" aria-label="Loading"><span className="metro-card-spinner" /></span>}
                    {playing && <i className="metro-song-playing" />}
                  </motion.span>
                  <strong>{song.title}</strong>
                  <span>{song.artist}{song.durationSec > 0 ? ` · ${formatPlaybackTime(song.durationSec)}` : ''}</span>
                </motion.button>
              )
            })}
          </motion.div>
        </motion.section>
      ))}

      {hasMore && (
        <div ref={loadMoreRef} className="metro-home-feed-sentinel">
          {loadingMore && (
            <div className="metro-home-more-loading" role="status" aria-live="polite">
              <span className="metro-home-more-equalizer" aria-hidden="true"><i /><i /><i /></span>
              <span>More picks are on the way</span>
            </div>
          )}
        </div>
      )}

      {!ytLoading && visibleSections.length === 0 && (
        <motion.section variants={sectionReveal}>
          <div className="sonic-empty">
            <div>
              <strong>No tracks loaded</strong>
              <p>Could not load recommendations. Check your connection and refresh.</p>
            </div>
          </div>
        </motion.section>
      )}
    </motion.div>
  )
}
