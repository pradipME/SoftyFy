from pathlib import Path
content = r"""import { useEffect, useMemo, useState } from 'react'
import { motion, type Variants } from 'framer-motion'
import { useNavigate } from 'react-router-dom'
import { Cover } from '../components/song/Cover'
import { PlayIcon } from '../components/ui/icons'
import { usePlayer } from '../context/PlayerContext'
import { formatPlaybackTime } from '../lib/format'
import { getCharts, mapYTSongsToSongs, searchSongs } from '../services/ytMusicApi'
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

type Filter = 'all' | 'trending' | 'bollywood' | 'english' | 'dhh' | 'new'
type YTSection = { id: string; eyebrow: string; title: string; songs: Song[]; tag: Filter }

const FILTERS: { key: Filter; label: string }[] = [
  { key: 'all', label: 'For you' },
  { key: 'trending', label: 'Trending' },
  { key: 'bollywood', label: 'Bollywood' },
  { key: 'new', label: 'New' },
  { key: 'dhh', label: 'DHH' },
  { key: 'english', label: 'English' },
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

export function HomePage() {
  const navigate = useNavigate()
  const { currentSong, status, playSong } = usePlayer()
  const [ytSections, setYtSections] = useState<YTSection[]>([])
  const [ytLoading, setYtLoading] = useState(true)
  const [filter, setFilter] = useState<Filter>('all')

  useEffect(() => {
    let cancelled = false
    async function loadYT() {
      setYtLoading(true)
      try {
        const [chartsRes, trendingRes, bollywoodRes, newRes, dhhRes, englishRes] = await Promise.allSettled([
          getCharts('IN'),
          searchSongs('trending hindi songs 2026', 18),
          searchSongs('new bollywood hits 2026', 18),
          searchSongs('latest hindi songs this week', 18),
          searchSongs('indian hip hop trending desi hip hop 2026', 18),
          searchSongs('top english pop hits trending 2026', 18),
        ])

        const next: YTSection[] = []
        const seen = new Set<string>()
        const push = (id: string, eyebrow: string, title: string, tag: Filter, songs: Song[]) => {
          const unique = cleanSongs(songs).filter((s) => {
            const k = s.videoId || s.id
            if (seen.has(k)) return false
            seen.add(k)
            return true
          })
          if (unique.length > 0) next.push({ id, eyebrow, title, songs: unique.slice(0, 18), tag })
        }

        if (chartsRes.status === 'fulfilled') {
          const chartSongs = cleanSongs(mapYTSongsToSongs(chartsRes.value?.songs?.items ?? []))
          push('yt-charts', 'YouTube Music charts', 'Top music right now', 'trending', chartSongs)
        }

        const fromSearch = (r: PromiseSettledResult<Song[]>) => (r.status === 'fulfilled' ? r.value : [])
        push('yt-trending', 'Trending now', 'Trending in India', 'trending', fromSearch(trendingRes))
        push('yt-new', 'Fresh drops', 'New music', 'new', fromSearch(newRes))
        push('yt-bollywood', 'Bollywood', 'New Bollywood trending', 'bollywood', fromSearch(bollywoodRes))
        push('yt-dhh', 'Desi Hip Hop', 'DHH on the rise', 'dhh', fromSearch(dhhRes))
        push('yt-english', 'Global', 'Trending English hits', 'english', fromSearch(englishRes))

        if (!cancelled) setYtSections(next)
      } catch (err) {
        console.error('[Home] Failed to load YT sections', err)
        if (!cancelled) setYtSections([])
      } finally {
        if (!cancelled) setYtLoading(false)
      }
    }
    void loadYT()
    return () => { cancelled = true }
  }, [])

  const heroSongs = useMemo(() => {
    const pool = (filter === 'all' ? ytSections : ytSections.filter((s) => s.tag === filter)).flatMap((s) => s.songs)
    const picks = cleanSongs(pool).slice(0, 9)
    if (currentSong && !picks.some((s) => s.id === currentSong.id) && picks.length > 0) {
      return [currentSong, ...picks].slice(0, 9)
    }
    return picks
  }, [ytSections, filter, currentSong])

  const visibleSections = useMemo(() => {
    if (filter === 'all') return ytSections
    return ytSections.filter((s) => s.tag === filter)
  }, [ytSections, filter])

  return (
    <motion.div className="sonic-page sonic-page--home metro-home" initial="hidden" animate="show" variants={stagger}>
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
        <motion.section variants={sectionReveal} aria-label="Loading YouTube Music">
          <div className="metro-section-heading">
            <div><p className="sonic-eyebrow">YouTube Music</p><h2>Loading fresh tracks...</h2></div>
          </div>
          <p className="text-muted text-sm">Fetching trending Bollywood, DHH & English hits.</p>
        </motion.section>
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
                <motion.button key={`hero-${song.id}`} type="button" className={`metro-quick-item${isCurrent ? ' is-current' : ''}${loading ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.97 }} onClick={() => playSong(song, heroSongs)} aria-busy={loading}>
                  <Cover src={song.coverSrc} alt="" className="metro-quick-cover" width={200} />
                  <span className="metro-quick-overlay metro-quick-copy">
                    <strong>{song.title}</strong>
                    <span>{song.artist}</span>
                  </span>
                  {loading ? (
                    <span className="metro-card-loading" aria-label="Loading"><span className="metro-card-spinner" /></span></span>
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
                <motion.button key={`${section.id}-${song.id}`} type="button" className={`metro-song-card${isCurrent ? ' is-current' : ''}${loading ? ' is-loading' : ''}`} variants={cardReveal} whileTap={{ scale: 0.96 }} onClick={() => playSong(song, section.songs)} aria-busy={loading}>
                  <motion.span className="metro-song-card-art" layoutId={`now-playing-art-${song.id}`}>
                    <Cover src={song.coverSrc} alt="" className="metro-song-cover" width={400} />
                    {loading && <span className="metro-card-loading metro-card-loading--cover" aria-label="Loading"><span className="metro-card-spinner" /></span></span>}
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

      {!ytLoading && visibleSections.length === 0 && (
        <motion.section variants={sectionReveal}>
          <div className="sonic-empty">
            <div>
              <strong>No tracks loaded</strong>
              <p>Could not fetch YouTube Music right now. Make sure backend is running on port 5000, then refresh.</p>
            </div>
          </div>
        </motion.section>
      )}
    </motion.div>
  )
}
"""
Path(r"C:\Projects\SoftyFy\frontend\src\pages\Home.tsx").write_text(content, encoding="utf-8")
print('ok')
