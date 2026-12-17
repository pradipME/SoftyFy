import { useCallback, useState } from 'react'
import { MotionConfig } from 'framer-motion'
import { HashRouter, Navigate, Route, Routes } from 'react-router-dom'
import { AppShell } from './components/layout/AppShell'
import { SplashScreen } from './components/layout/SplashScreen'
import { DebugOverlay } from './components/debug/DebugOverlay'
import { PwaUpdater } from './components/pwa/PwaUpdater'
import { InstallPrompt } from './components/pwa/InstallPrompt'
import { PlayerProvider } from './context/PlayerContext'
import { ListeningRoomProvider } from './context/ListeningRoomContext'
import { HomePage } from './pages/Home'
import { LibraryPage } from './pages/Library'
import { SearchPage } from './pages/Search'
import { YTMusicHomePage } from './pages/ytmusic/YTMusicHomePage'
import { ArtistPage } from './pages/ytmusic/ArtistPage'
import { AlbumPage } from './pages/ytmusic/AlbumPage'
import { PlaylistPage } from './pages/ytmusic/PlaylistPage'
import { ChartsPage } from './pages/ytmusic/ChartsPage'
import { BrowsePage } from './pages/ytmusic/BrowsePage'
import { TogetherPage } from './pages/Together'

export default function App() {
  const [splashDone, setSplashDone] = useState(false)
  const handleSplashDone = useCallback(() => setSplashDone(true), [])

  return (
    <MotionConfig reducedMotion="user">
      {!splashDone && <SplashScreen onDone={handleSplashDone} />}
      <HashRouter>
        <PlayerProvider>
          <ListeningRoomProvider>
            <Routes>
              <Route element={<AppShell />}>
                <Route index element={<HomePage />} />
                <Route path="search" element={<SearchPage />} />
                <Route path="library" element={<LibraryPage />} />
                <Route path="together" element={<TogetherPage />} />
                {/* Discover routes */}
                <Route path="discover" element={<YTMusicHomePage />} />
                <Route path="discover/artist/:browseId" element={<ArtistPage />} />
                <Route path="discover/album/:browseId" element={<AlbumPage />} />
                <Route path="discover/playlist/:browseId" element={<PlaylistPage />} />
                <Route path="discover/charts" element={<ChartsPage />} />
                <Route path="discover/browse" element={<BrowsePage />} />
                <Route path="discover/browse/:params" element={<BrowsePage />} />
                <Route path="*" element={<Navigate to="/" replace />} />
              </Route>
            </Routes>
            <DebugOverlay />
            <InstallPrompt />
            <PwaUpdater />
          </ListeningRoomProvider>
        </PlayerProvider>
      </HashRouter>
    </MotionConfig>
  )
}
