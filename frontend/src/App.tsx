import { useCallback, useEffect, useState } from 'react'
import { MotionConfig } from 'framer-motion'
import { HashRouter, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { AppShell } from './components/layout/AppShell'
import { SplashScreen } from './components/layout/SplashScreen'
import { DebugOverlay } from './components/debug/DebugOverlay'
import { PwaUpdater } from './components/pwa/PwaUpdater'
import { InstallPrompt } from './components/pwa/InstallPrompt'
import { PlayerProvider } from './context/PlayerContext'
import { HomePage } from './pages/Home'
import { LibraryPage } from './pages/Library'
import { SearchPage } from './pages/Search'
import { YTMusicHomePage } from './pages/ytmusic/YTMusicHomePage'
import { ArtistPage } from './pages/ytmusic/ArtistPage'
import { AlbumPage } from './pages/ytmusic/AlbumPage'
import { PlaylistPage } from './pages/ytmusic/PlaylistPage'
import { ChartsPage } from './pages/ytmusic/ChartsPage'
import { BrowsePage } from './pages/ytmusic/BrowsePage'

function LaunchToHome() {
  const location = useLocation()
  const navigate = useNavigate()

  useEffect(() => {
    // Launch redirect, not a route guard: runs once on mount so a restored
    // session hash (e.g. /#/library) lands on Home, while in-app navigation
    // to Library/Search/Qwali keeps working.
    if (location.pathname !== '/') navigate('/', { replace: true })
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  return null
}

export default function App() {
  const [splashDone, setSplashDone] = useState(false)
  const handleSplashDone = useCallback(() => setSplashDone(true), [])

  return (
    <MotionConfig reducedMotion="user">
      {!splashDone && <SplashScreen onDone={handleSplashDone} />}
      <HashRouter>
        <LaunchToHome />
        <PlayerProvider>
          <Routes>
            <Route element={<AppShell />}>
              <Route index element={<HomePage />} />
              <Route path="search" element={<SearchPage />} />
              <Route path="library" element={<LibraryPage />} />
              {/* YouTube Music Routes */}
              <Route path="ytmusic" element={<YTMusicHomePage />} />
              <Route path="ytmusic/artist/:browseId" element={<ArtistPage />} />
              <Route path="ytmusic/album/:browseId" element={<AlbumPage />} />
              <Route path="ytmusic/playlist/:browseId" element={<PlaylistPage />} />
              <Route path="ytmusic/charts" element={<ChartsPage />} />
              <Route path="ytmusic/browse" element={<BrowsePage />} />
              <Route path="ytmusic/browse/:params" element={<BrowsePage />} />
              <Route path="*" element={<Navigate to="/" replace />} />
            </Route>
          </Routes>
          <DebugOverlay />
          <InstallPrompt />
      <PwaUpdater />
        </PlayerProvider>
      </HashRouter>
    </MotionConfig>
  )
}
