import { useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { SongList } from '../components/song/SongList'
import { ArrowLeftIcon, ArrowRightIcon, HeartIcon, MoreIcon, PlayIcon, SearchIcon } from '../components/ui/icons'
import { usePlayer } from '../context/PlayerContext'
import { useLikedSongs } from '../hooks/useLikedSong'
import { formatPlaybackTime } from '../lib/format'
import type { Song } from '../types/song'

type SortKey = 'title' | 'artist' | 'duration'
const SORT_OPTIONS: { key: SortKey; label: string }[] = [
  { key: 'title', label: 'Title' },
  { key: 'artist', label: 'Artist' },
  { key: 'duration', label: 'Duration' },
]

function sortSongs(songs: Song[], key: SortKey, ascending: boolean): Song[] {
  const sorted = [...songs].sort((a, b) => key === 'duration'
    ? a.durationSec - b.durationSec
    : key === 'artist' ? a.artist.localeCompare(b.artist) : a.title.localeCompare(b.title))
  return ascending ? sorted : sorted.reverse()
}

export function LibraryPage() {
  const [searchParams] = useSearchParams()
  const songs = useLikedSongs()
  return searchParams.get('album') === 'Liked Songs'
    ? <LikedSongsFolder songs={songs} />
    : <LibraryHome songs={songs} />
}

function LibraryHome({ songs }: { songs: Song[] }) {
  return (
    <div className="sonic-page sonic-page--compact">
      <header>
        <p className="sonic-eyebrow">YOUR COLLECTION</p>
        <h1 className="sonic-page-title mt-3">Your Library</h1>
        <p className="sonic-page-intro">{songs.length} liked {songs.length === 1 ? 'song' : 'songs'} saved here.</p>
      </header>

      <div className="metro-albums-grid" aria-label="Your folders">
        <Link to="/library?album=Liked%20Songs" className="metro-album-tile metro-liked-songs-tile" aria-label={`Liked Songs, ${songs.length} songs`}>
          <span className="metro-liked-songs-art" aria-hidden="true"><HeartIcon /></span>
          <span className="metro-album-tile-title">Liked Songs<small>{songs.length} songs</small></span>
        </Link>
      </div>
    </div>
  )
}

function LikedSongsFolder({ songs }: { songs: Song[] }) {
  const navigate = useNavigate()
  const { playSong } = usePlayer()
  const [sortKey, setSortKey] = useState<SortKey>('title')
  const [ascending, setAscending] = useState(true)
  const [moreOpen, setMoreOpen] = useState(false)
  const sorted = useMemo(() => sortSongs(songs, sortKey, ascending), [songs, sortKey, ascending])
  const totalDuration = songs.reduce((sum, song) => sum + song.durationSec, 0)

  return (
    <div className="sonic-page sonic-page--compact metro-album-page">
      <div className="metro-album-toolbar">
        <button type="button" onClick={() => navigate('/library')} aria-label="Back to library"><ArrowLeftIcon /></button>
        <Link to="/search" aria-label="Search"><SearchIcon /></Link>
      </div>

      <header className="metro-album-detail metro-liked-songs-detail">
        <div className="metro-album-detail-art">
          <div className="metro-liked-songs-art" aria-hidden="true"><HeartIcon /></div>
          <span>Liked Songs</span>
        </div>
        <h1>Liked Songs</h1>
        <p className="metro-album-source">Your personal collection</p>
        <p className="metro-album-meta">{songs.length} songs{totalDuration > 0 ? ` · ${formatPlaybackTime(totalDuration)}` : ''}</p>
        <div className="metro-album-controls">
          <button type="button" className="metro-album-play-all" onClick={() => sorted[0] && playSong(sorted[0], sorted)} aria-label="Play liked songs" disabled={sorted.length === 0}><PlayIcon /></button>
          <div className="metro-album-more-wrap">
            <button type="button" className="metro-album-more" onClick={() => setMoreOpen((value) => !value)} aria-label="Liked songs options" aria-expanded={moreOpen}><MoreIcon /></button>
            {moreOpen && <div className="metro-album-more-menu" role="menu">{SORT_OPTIONS.map(({ key, label }) => <button key={key} type="button" role="menuitem" onClick={() => { setSortKey(key); setMoreOpen(false) }}>Sort by {label}</button>)}<button type="button" role="menuitem" onClick={() => { setAscending((value) => !value); setMoreOpen(false) }}>Reverse order</button></div>}
          </div>
        </div>
      </header>

      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="sonic-sortbar" aria-label="Sort liked songs">
          <span className="sonic-sort-label">Order by</span>
          {SORT_OPTIONS.map(({ key, label }) => <button key={key} type="button" className={`sonic-sort-button${sortKey === key ? ' is-active' : ''}`} aria-pressed={sortKey === key} onClick={() => setSortKey(key)}>{label}</button>)}
          <button type="button" className="sonic-sort-button flex w-9 items-center justify-center" aria-label={ascending ? 'Sorted ascending, reverse order' : 'Sorted descending, reverse order'} onClick={() => setAscending((value) => !value)}>{ascending ? <ArrowRightIcon className="h-3.5 w-3.5" /> : <ArrowLeftIcon className="h-3.5 w-3.5" />}</button>
        </div>
      </div>

      {sorted.length > 0
        ? <SongList songs={sorted} queue={sorted} />
        : <div className="sonic-empty" role="status"><div><strong>No liked songs yet</strong><p>Tap the heart in the player to save a song here.</p></div></div>}
    </div>
  )
}
