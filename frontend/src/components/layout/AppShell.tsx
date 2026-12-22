import { useEffect, useState, type CSSProperties } from 'react'
import { LayoutGroup } from 'framer-motion'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { usePlayer } from '../../context/PlayerContext'
import { AmbientBackground } from '../ambient/AmbientBackground'
import { CoverBackground } from '../ambient/CoverBackground'
import { RouteTransition } from '../motion/RouteTransition'
import { NowPlayingSheet } from '../player/NowPlayingSheet'
import { PlayerBar } from '../player/PlayerBar'
import { BottomNav } from './BottomNav'
import { Sidebar } from './Sidebar'
import { DownloadIcon, HistoryIcon, PeopleIcon, SearchIcon, TrendingIcon, UserIcon } from '../ui/icons'
import { AboutSheet } from '../ui/AboutSheet'

const ROUTE_LABELS: Record<string, string> = {
  '/': 'Home',
  '/discover': 'Explore',
  '/search': 'Search',
  '/library': 'Library',
  '/together': 'Listen Together',
}

/** Shared responsive chrome and persistent playback surfaces. */
export function AppShell() {
  const { currentSong } = usePlayer()
  const [sheetOpen, setSheetOpen] = useState(false)
  const [artworkOrigin, setArtworkOrigin] = useState<'desktop' | 'mobile' | null>(null)
  const [aboutOpen, setAboutOpen] = useState(false)
  const [keyboardOffset, setKeyboardOffset] = useState(0)
  const location = useLocation()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const [topQuery, setTopQuery] = useState(() => searchParams.get('q') ?? '')
  const album = searchParams.get('album')
  const isAlbumDetail = location.pathname === '/library' && Boolean(album)
  const isSearchPage = location.pathname === '/search'
  const isArtistPage = location.pathname.startsWith('/discover/artist/')
  const isHomePage = location.pathname === '/'
  const pageLabel = album ?? (isArtistPage ? 'Artist' : ROUTE_LABELS[location.pathname] ?? 'Home')

  useEffect(() => {
    setTopQuery(searchParams.get('q') ?? '')
  }, [searchParams, location.pathname])

  useEffect(() => {
    const openPlayer = () => {
      setArtworkOrigin(null)
      setSheetOpen(true)
    }
    document.addEventListener('softyfy:open-player', openPlayer)
    return () => document.removeEventListener('softyfy:open-player', openPlayer)
  }, [])

  useEffect(() => {
    const viewport = window.visualViewport
    let wasKeyboardOpen = false
    let baselineHeight = Math.max(window.screen.availHeight, window.innerHeight, document.documentElement.clientHeight)

    const updateKeyboardState = () => {
      const active = document.activeElement
      const isTextEntry = active instanceof HTMLTextAreaElement ||
        (active instanceof HTMLInputElement && !['button', 'checkbox', 'radio', 'submit', 'reset', 'file', 'range', 'color'].includes(active.type)) ||
        (active instanceof HTMLElement && active.isContentEditable)
      const layoutHeight = Math.max(window.innerHeight, document.documentElement.clientHeight)
      const visibleHeight = viewport?.height ?? layoutHeight
      const shrinkage = Math.max(baselineHeight - layoutHeight, layoutHeight - visibleHeight)
      const threshold = Math.max(140, baselineHeight * 0.18)
      const nextKeyboardOpen = shrinkage > threshold && (isTextEntry || wasKeyboardOpen)
      const visibleBottom = (viewport?.offsetTop ?? 0) + visibleHeight
      // Keep the keyboard-open flag stable while the visual viewport pans as
      // the user scrolls around a focused search field.
      const nextKeyboardOffset = nextKeyboardOpen
        ? Math.max(0, baselineHeight - visibleBottom, shrinkage)
        : 0

      if (!isTextEntry && !nextKeyboardOpen) {
        baselineHeight = Math.max(window.screen.availHeight, layoutHeight, visibleHeight)
      }
      wasKeyboardOpen = nextKeyboardOpen
      setKeyboardOffset((current) => current === nextKeyboardOffset ? current : nextKeyboardOffset)
    }

    viewport?.addEventListener('resize', updateKeyboardState)
    viewport?.addEventListener('scroll', updateKeyboardState)
    window.addEventListener('resize', updateKeyboardState)
    window.addEventListener('scroll', updateKeyboardState, { passive: true })
    document.addEventListener('focusin', updateKeyboardState)
    document.addEventListener('focusout', updateKeyboardState)
    updateKeyboardState()

    return () => {
      viewport?.removeEventListener('resize', updateKeyboardState)
      viewport?.removeEventListener('scroll', updateKeyboardState)
      window.removeEventListener('resize', updateKeyboardState)
      window.removeEventListener('scroll', updateKeyboardState)
      document.removeEventListener('focusin', updateKeyboardState)
      document.removeEventListener('focusout', updateKeyboardState)
    }
  }, [])

  const submitTopSearch = (e: React.FormEvent) => {
    e.preventDefault()
    const q = topQuery.trim()
    if (!q) {
      navigate('/search')
      return
    }
    navigate(`/search?q=${encodeURIComponent(q)}`)
  }

  return (
    <div
      className={`sonic-shell relative isolate min-h-dvh bg-base text-fg${isAlbumDetail ? ' is-album-detail' : ''}${isSearchPage ? ' is-search-page' : ''}${isArtistPage ? ' is-artist-page' : ''}${keyboardOffset > 0 ? ' is-virtual-keyboard-open' : ''}`}
      style={{ '--softyfy-keyboard-offset': `${keyboardOffset}px` } as CSSProperties}
    >
      <LayoutGroup id="softyfy-player-art">
        <AmbientBackground />
        <CoverBackground />
        <Sidebar />
        <main className="sonic-main">
          <div className="sonic-main-inner">
            <header className="metro-mobile-header md:hidden">
              <h1 className="metro-page-name">{pageLabel}</h1>
              <div className="metro-mobile-actions">
                {!isHomePage && <Link to="/library" aria-label="History"><HistoryIcon /></Link>}
                {!isHomePage && <Link to="/search" aria-label="Explore"><TrendingIcon /></Link>}
                <Link to="/together" aria-label="Listen together"><PeopleIcon /></Link>
                <a href="https://github.com/pradipME/SoftyFy/releases/latest/download/SoftyFy-native.apk" className="metro-native-app-link" aria-label="Download the Android app" title="Download the Android app"><img src={`${import.meta.env.BASE_URL}icons/icon-192.png`} alt="" /><DownloadIcon /><span>App</span></a>
                <button type="button" onClick={() => setAboutOpen(true)} aria-label="Profile"><UserIcon /></button>
              </div>
            </header>
            <header className="sonic-topbar yt-topbar">
              <div className="yt-topbar-left">
                <span className="yt-topbar-brand">SoftyFy</span>
              </div>
              <form className="yt-topbar-search" onSubmit={submitTopSearch} role="search">
                <input
                  type="search"
                  value={topQuery}
                  onChange={(e) => setTopQuery(e.target.value)}
                  placeholder="Search songs, albums, artists"
                  aria-label="Search music"
                  className="yt-topbar-search-input"
                />
                <button type="submit" className="yt-topbar-search-btn" aria-label="Search">
                  <SearchIcon />
                </button>
              </form>
              <div className="yt-topbar-actions">
                <Link to="/search" className="yt-topbar-icon" aria-label="Explore"><TrendingIcon /></Link>
                <a href="https://github.com/pradipME/SoftyFy/releases/latest/download/SoftyFy-native.apk" className="yt-topbar-icon yt-app-download-link" aria-label="Download the Android app" title="Download the Android app"><img src={`${import.meta.env.BASE_URL}icons/icon-192.png`} alt="" /><DownloadIcon /><span>Get app</span></a>
                <button type="button" className="yt-topbar-icon yt-topbar-avatar" onClick={() => setAboutOpen(true)} aria-label="Profile">
                  <UserIcon />
                </button>
              </div>
            </header>
            <RouteTransition />
          </div>
        </main>
        <PlayerBar onOpenSheet={(source) => { setArtworkOrigin(source); setSheetOpen(true) }} />
        <BottomNav onNavigate={() => setSheetOpen(false)} />
        <NowPlayingSheet
          open={sheetOpen}
          onClose={() => setSheetOpen(false)}
          artworkLayoutId={artworkOrigin === 'mobile'
            ? currentSong ? `mobile-player-art-${currentSong.id}` : undefined
            : artworkOrigin === 'desktop'
              ? currentSong ? `desktop-player-art-${currentSong.id}` : undefined
              : undefined}
        />
        <AboutSheet open={aboutOpen} onClose={() => setAboutOpen(false)} />
      </LayoutGroup>
    </div>
  )
}
